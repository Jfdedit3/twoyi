/* SPDX-License-Identifier: MPL-2.0 */
package io.twoyi.utils;

import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.regex.*;

/** Shared bounded downloader. Only verified complete files are published. */
public final class ParallelRomDownloader {
    public static final int CONNECTIONS = 28;
    private static final long MIN_SEGMENT = 256 * 1024L;
    private static final long RESERVE = 32 * 1024 * 1024L;
    private static final Pattern RANGE = Pattern.compile("bytes (\\d+)-(\\d+)/(\\d+)", Pattern.CASE_INSENSITIVE);
    private static final int RETRIES = 5;
    public interface Progress { void update(long done, long total, int connections); }
    interface Connector { HttpURLConnection connect(URL url) throws IOException; }
    private final Connector connector;
    private final Set<HttpURLConnection> live = ConcurrentHashMap.newKeySet();
    private final AtomicBoolean abort = new AtomicBoolean();
    private ParallelRomDownloader(Connector connector) { this.connector = connector; }

    public static void download(String link, File target, String expected, long exactSize,
                                long maxSize, Progress progress) throws IOException {
        new ParallelRomDownloader(u -> (HttpURLConnection)u.openConnection())
            .run(link, target, expected, exactSize, maxSize, progress);
    }
    // Package-private seam for host-side tests; public callers always use HTTPS.
    static void testDownload(String link, File target, String expected, long exactSize,
                             long maxSize, Progress progress, Connector connector) throws IOException {
        new ParallelRomDownloader(connector).run(link,target,expected,exactSize,maxSize,progress);
    }

    private static final class UnsupportedRange extends IOException {
        UnsupportedRange(String message) { super(message); }
    }
    private static final class Probe {
        final long total; final boolean ranges;
        Probe(long total, boolean ranges) {this.total=total;this.ranges=ranges;}
    }
    private static InterruptedIOException cancelled() {return new InterruptedIOException("ROM download cancelled; partial segments retained");}
    private void check() throws InterruptedIOException {
        if (abort.get() || Thread.currentThread().isInterrupted()) throw cancelled();
    }
    private HttpURLConnection open(String link, String range) throws IOException {
        URL url=new URL(link);
        for(int i=0;i<8;i++){
            check();
            if(!"https".equalsIgnoreCase(url.getProtocol()))throw new IOException("HTTPS required for ROM downloads");
            HttpURLConnection c=connector.connect(url);
            live.add(c);
            try {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(20000);
                c.setReadTimeout(30000);
                c.setRequestProperty("Accept-Encoding","identity");
                c.setRequestProperty("User-Agent","Twoyi-ROM/0.7.1");
                if(range!=null)c.setRequestProperty("Range",range);
                int code=c.getResponseCode();
                if(code>=300&&code<400){
                    String next=c.getHeaderField("Location");
                    close(c);
                    if(next==null)throw new IOException("Missing redirect");
                    url=new URL(url,next);continue;
                }
                check();
                return c;
            }catch(IOException|RuntimeException e){close(c);throw e;}
        }
        throw new IOException("Too many redirects");
    }
    private void close(HttpURLConnection c){if(c!=null){live.remove(c);c.disconnect();}}
    private void cancelConnections(){abort.set(true);for(HttpURLConnection c:live)c.disconnect();}
    private static long[] parseRange(HttpURLConnection c)throws IOException{
        String raw=c.getHeaderField("Content-Range");
        Matcher m=RANGE.matcher(raw==null?"":raw.trim());
        if(!m.matches())throw new UnsupportedRange("Invalid Content-Range");
        try{return new long[]{Long.parseLong(m.group(1)),Long.parseLong(m.group(2)),Long.parseLong(m.group(3))};}
        catch(NumberFormatException e){throw new IOException("Invalid range size",e);}
    }
    private Probe probe(String link)throws IOException{
        HttpURLConnection c=null;
        try{
            c=open(link,"bytes=0-0");
            int status=c.getResponseCode();
            if(status==206){
                long[] r=parseRange(c);
                if(r[0]!=0||r[1]!=0||r[2]<=0)throw new UnsupportedRange("Invalid range probe");
                return new Probe(r[2],true);
            }
            if(status==200)return new Probe(c.getContentLengthLong(),false);
            if(status==416)return new Probe(-1,false);
            throw new IOException("ROM server HTTP "+status);
        }catch(UnsupportedRange e){return new Probe(-1,false);}
        finally{close(c);}
    }
    private static void validateSize(long total,long exact,long max)throws IOException{
        if(total==0||total>max||(exact>0&&total>0&&total!=exact))throw new IOException("Unexpected ROM size: "+total);
    }
    private static void space(File dir,long bytes)throws IOException{
        if(bytes>0&&dir.getUsableSpace()<bytes+RESERVE)throw new IOException("Not enough storage for ROM download");
    }
    private static long boundary(long total,int i,int count){return (total/count)*i+Math.min(i,total%count);}
    private static File segment(File folder,int i){return new File(folder,"segment-"+i+".part");}
    private static void removeParts(File folder)throws IOException{
        File[] files=folder.listFiles();
        if(files!=null)for(File file:files)if(file.getName().matches("segment-[0-9]+\\.part"))Files.deleteIfExists(file.toPath());
        Files.deleteIfExists(folder.toPath());
    }
    private static String hash(File file)throws IOException{
        MessageDigest md=digest();
        try(InputStream in=new BufferedInputStream(new FileInputStream(file))){
            byte[] buf=new byte[1<<20];int n;while((n=in.read(buf))!=-1){if(Thread.currentThread().isInterrupted())throw cancelled();md.update(buf,0,n);}
        }
        return hex(md.digest());
    }
    private static MessageDigest digest()throws IOException{
        try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IOException(e);}
    }
    private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.US,"%02x",v&255));return s.toString();}
    private void run(String link,File target,String expected,long exact,long max,Progress cb)throws IOException{
        if(expected==null||!expected.matches("[0-9a-f]{64}"))throw new IOException("Invalid ROM SHA-256");
        File parent=target.getAbsoluteFile().getParentFile();
        if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Cannot create download directory");
        if(target.isFile()&&(exact<=0||target.length()==exact)&&expected.equals(hash(target))){cb.update(target.length(),target.length(),0);return;}
        Probe p=probe(link);validateSize(p.total,exact,max);
        File merged=new File(parent,target.getName()+".assembling");
        Files.deleteIfExists(merged.toPath());
        int count=p.ranges&&p.total>0?(int)Math.min(CONNECTIONS,Math.max(1,p.total/MIN_SEGMENT)):1;
        if(count>1){
            File folder=new File(parent,target.getName()+".segments-"+expected+"-"+p.total+"-"+count);
            if(!folder.isDirectory()&&!folder.mkdirs())throw new IOException("Cannot create resume directory");
            try{
                parallel(link,folder,p.total,count,cb);
                check();
                space(parent,p.total);
                MessageDigest md=digest();
                try(OutputStream out=new BufferedOutputStream(new FileOutputStream(merged))){
                    byte[] buf=new byte[1<<20];
                    for(int i=0;i<count;i++){
                        check();
                        File part=segment(folder,i);
                        if(part.length()!=boundary(p.total,i+1,count)-boundary(p.total,i,count))throw new IOException("Incomplete segment");
                        try(InputStream in=new BufferedInputStream(new FileInputStream(part))){
                            int n;while((n=in.read(buf))!=-1){check();md.update(buf,0,n);out.write(buf,0,n);}
                        }
                    }
                }
                if(merged.length()!=p.total||!expected.equals(hex(md.digest()))){
                    removeParts(folder);
                    throw new IOException("ROM SHA-256 mismatch; invalid segments cleared");
                }
                Files.move(merged.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
                removeParts(folder);
                cb.update(p.total,p.total,count);
                return;
            }catch(UnsupportedRange e){
                // Only fall back after all range workers have terminated.
                abort.set(false);
                removeParts(folder);
            }finally{Files.deleteIfExists(merged.toPath());}
        }
        check();
        try{
            sequential(link,merged,expected,exact,max,cb);
            Files.move(merged.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
        }finally{Files.deleteIfExists(merged.toPath());}
    }
    private static final class Report {
        final Progress cb; final long total; final int count;
        final AtomicLong done=new AtomicLong(); long last;
        Report(Progress cb,long total,int count){this.cb=cb;this.total=total;this.count=count;}
        void add(long n){done.addAndGet(n);emit(false);}
        synchronized void emit(boolean force){long now=System.nanoTime();if(force||now-last>=250000000L){last=now;cb.update(done.get(),total,count);}}
    }
    private void parallel(String link,File folder,long total,int count,Progress cb)throws IOException{
        Report report=new Report(cb,total,count);
        for(int i=0;i<count;i++){
            File f=segment(folder,i);long size=boundary(total,i+1,count)-boundary(total,i,count);
            if(f.exists()&&f.length()>size)Files.delete(f.toPath());
            report.done.addAndGet(f.length());
        }
        space(folder,total-report.done.get()+total);
        report.emit(true);
        ExecutorService pool=Executors.newFixedThreadPool(count);
        CompletionService<Void> completion=new ExecutorCompletionService<>(pool);
        IOException failure=null;
        try{
            for(int i=0;i<count;i++){
                final int id=i;
                completion.submit(()->{fetchSegment(link,segment(folder,id),boundary(total,id,count),boundary(total,id+1,count)-1,total,report);return null;});
            }
            for(int i=0;i<count;i++)completion.take().get();
        }catch(InterruptedException e){failure=cancelled();Thread.currentThread().interrupt();}
        catch(ExecutionException e){Throwable cause=e.getCause();failure=cause instanceof IOException?(IOException)cause:new IOException("ROM worker failed",cause);}
        finally{
            if(failure!=null)cancelConnections();
            pool.shutdownNow();
            boolean interrupted=Thread.interrupted();
            boolean terminated=false;
            try{terminated=pool.awaitTermination(40,TimeUnit.SECONDS);}
            catch(InterruptedException e){interrupted=true;cancelConnections();}
            finally{if(interrupted)Thread.currentThread().interrupt();}
            if(!terminated)throw new IOException("ROM workers did not stop; retry later");
        }
        if(failure!=null)throw failure;
        report.emit(true);
    }
    private void fetchSegment(String link,File part,long start,long end,long total,Report report)throws IOException{
        long size=end-start+1;
        IOException last=null;
        for(int attempt=0;attempt<RETRIES;attempt++){
            check();
            long have=part.length();if(have==size)return;
            HttpURLConnection c=null;
            try{
                long offset=start+have;
                c=open(link,"bytes="+offset+"-"+end);
                int code=c.getResponseCode();
                if(code==200||code==416)throw new UnsupportedRange("Server declined byte-range request");
                if(code!=206)throw new IOException("ROM segment HTTP "+code);
                long[] r=parseRange(c);
                if(r[0]!=offset||r[1]!=end||r[2]!=total)throw new UnsupportedRange("Server returned a different range");
                long remain=size-have;
                try(InputStream in=new BufferedInputStream(c.getInputStream());OutputStream out=new BufferedOutputStream(new FileOutputStream(part,true))){
                    byte[] buf=new byte[128*1024];
                    while(remain>0){
                        check();int n=in.read(buf,0,(int)Math.min(buf.length,remain));if(n<0)throw new EOFException("Incomplete ROM segment");
                        out.write(buf,0,n);remain-=n;report.add(n);
                    }
                }
                if(part.length()!=size)throw new IOException("Segment length mismatch");
                return;
            }catch(UnsupportedRange e){throw e;}
            catch(IOException e){
                if(abort.get()||Thread.currentThread().isInterrupted())throw cancelled();
                last=e;
                // Buffered writes are flushed on close; retain completed bytes.
                if(part.length()==size)return;
            }finally{close(c);}
            if(attempt+1<RETRIES)try{Thread.sleep(500L*(1L<<attempt)+ThreadLocalRandom.current().nextInt(400));}
            catch(InterruptedException e){Thread.currentThread().interrupt();throw cancelled();}
        }
        throw new IOException("ROM segment failed after "+RETRIES+" attempts; partial download saved",last);
    }
    private void sequential(String link,File output,String expected,long exact,long max,Progress cb)throws IOException{
        HttpURLConnection c=null;
        try{
            c=open(link,null);
            int status=c.getResponseCode();if(status!=200)throw new IOException("ROM server HTTP "+status);
            long total=c.getContentLengthLong(),done=0;
            validateSize(total,exact,max);space(output.getParentFile(),total>0?total:exact);
            MessageDigest md=digest();Report report=new Report(cb,total>0?total:exact,1);report.emit(true);
            try(InputStream in=new BufferedInputStream(c.getInputStream());OutputStream out=new BufferedOutputStream(new FileOutputStream(output))){
                byte[] b=new byte[1<<20];int n;while((n=in.read(b))!=-1){
                    check();done+=n;if(done>max||(exact>0&&done>exact))throw new IOException("ROM too large");md.update(b,0,n);out.write(b,0,n);report.add(n);
                }
            }
            if((total>0&&done!=total)||(exact>0&&done!=exact)||!expected.equals(hex(md.digest())))throw new IOException("Incomplete ROM or SHA-256 mismatch");
            report.emit(true);
        }finally{close(c);}
    }
}
