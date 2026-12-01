/* SPDX-License-Identifier: GPL-3.0-only */
package io.twoyi;
import java.io.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

final class ModernHelper implements Closeable {
    interface Event{void receive(String name,String[] args);}
    final Process process;
    final BufferedWriter writer;
    final CountDownLatch ready=new CountDownLatch(1);
    final ConcurrentHashMap<String,CompletableFuture<String[]>> pending=new ConcurrentHashMap<>();
    final AtomicLong ids=new AtomicLong();
    volatile boolean exited;
    static String escape(String s){return s.replace("\\","\\\\").replace("\n","\\n").replace("\r","\\r").replace("\t","\\t");}
    static String unescape(String s){StringBuilder o=new StringBuilder();for(int i=0;i<s.length();i++){char c=s.charAt(i);if(c=='\\'&&i+1<s.length()){c=s.charAt(++i);if(c=='n')c='\n';else if(c=='r')c='\r';else if(c=='t')c='\t';}o.append(c);}return o.toString();}
    ModernHelper(File exe,File base,File log,Event callback)throws IOException{
        ProcessBuilder pb=new ProcessBuilder(exe.getAbsolutePath(),"--rootless","--base",base.getAbsolutePath());
        pb.redirectError(ProcessBuilder.Redirect.appendTo(log));process=pb.start();
        writer=new BufferedWriter(new OutputStreamWriter(process.getOutputStream(),java.nio.charset.StandardCharsets.UTF_8));
        Thread reader=new Thread(()->{
            try(BufferedReader r=new BufferedReader(new InputStreamReader(process.getInputStream(),java.nio.charset.StandardCharsets.UTF_8))){
                String line;while((line=r.readLine())!=null){String[] a=line.split("\t",-1);if(a.length<2)continue;
                    if(a[0].equals("*")){if(a[1].equals("ready"))ready.countDown();else{String[] args=java.util.Arrays.copyOfRange(a,2,a.length);for(int i=0;i<args.length;i++)args[i]=unescape(args[i]);callback.receive(a[1],args);}}
                    else if(a.length>=3){CompletableFuture<String[]> waiter=pending.remove(a[0]);if(waiter!=null)waiter.complete(new String[]{a[1],unescape(a[2])});}
                }
            }catch(IOException ignored){}finally{exited=true;ready.countDown();for(CompletableFuture<String[]> v:pending.values())v.completeExceptionally(new IOException("Engine exited"));callback.receive("helper_exit",new String[0]);}
        },"modern-helper-reader");reader.setDaemon(true);reader.start();
    }
    void awaitReady()throws Exception{if(!ready.await(60,TimeUnit.SECONDS)||exited)throw new IOException("Wayondroid helper could not start");}
    synchronized void write(String id,String cmd,String...args)throws IOException{writer.write(id+"\t"+cmd);for(String arg:args)writer.write("\t"+escape(arg));writer.newLine();writer.flush();}
    String request(long timeout,String cmd,String...args)throws Exception{
        String id=Long.toString(ids.incrementAndGet());CompletableFuture<String[]> f=new CompletableFuture<>();pending.put(id,f);
        try{write(id,cmd,args);String[] reply=f.get(timeout,TimeUnit.SECONDS);if(!reply[0].equals("ok"))throw new IOException(cmd+": "+reply[1]);return reply[1];}finally{pending.remove(id);}
    }
    void send(String cmd,String...args){try{write("-",cmd,args);}catch(IOException ignored){}}
    public void close(){process.destroy();try{writer.close();}catch(IOException ignored){}}
}
