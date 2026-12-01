package io.twoyi.utils;

import com.sun.net.httpserver.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.regex.*;

public final class ParallelRomDownloaderTest {
    private static final byte[] DATA=new byte[8*1024*1024+31];
    private static final Pattern RANGE=Pattern.compile("bytes=(\\d+)-(\\d+)");
    private static final Set<Long> starts=ConcurrentHashMap.newKeySet();
    private static final AtomicInteger mode=new AtomicInteger();
    private static final AtomicBoolean shortened=new AtomicBoolean();
    private static final AtomicLong retryOffset=new AtomicLong(-1);
    private static final AtomicBoolean resumed=new AtomicBoolean();
    static {new Random(123).nextBytes(DATA);}
    private static void serve(HttpExchange x)throws IOException {
        try {
            String range=x.getRequestHeaders().getFirst("Range");
            if(range==null||mode.get()==1){
                x.sendResponseHeaders(200,DATA.length);
                try(OutputStream out=x.getResponseBody()){out.write(DATA);}
                return;
            }
            Matcher m=RANGE.matcher(range);
            if(!m.matches()){x.sendResponseHeaders(416,-1);return;}
            int start=Integer.parseInt(m.group(1)),end=Integer.parseInt(m.group(2)),len=end-start+1;
            if(start<0||end>=DATA.length||len<1){x.sendResponseHeaders(416,-1);return;}
            x.getResponseHeaders().set("Content-Range","bytes "+start+"-"+end+"/"+DATA.length);
            if(start!=end)starts.add((long)start);
            if(start==retryOffset.get())resumed.set(true);
            if(mode.get()==2&&len>10000&&shortened.compareAndSet(false,true)){
                int partial=len/2;retryOffset.set((long)start+partial);
                x.sendResponseHeaders(206,partial);
                try(OutputStream out=x.getResponseBody()){out.write(DATA,start,partial);}
                return;
            }
            x.sendResponseHeaders(206,len);
            try(OutputStream out=x.getResponseBody()){out.write(DATA,start,len);}
        }finally{x.close();}
    }
    private static void require(boolean value,String message){if(!value)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        HttpServer server=HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(),0),64);
        ExecutorService threads=Executors.newFixedThreadPool(32);server.setExecutor(threads);server.createContext("/rom",ParallelRomDownloaderTest::serve);server.start();
        Path tmp=Files.createTempDirectory("twoyi-rom-test");
        String url="http://127.0.0.1:"+server.getAddress().getPort()+"/rom";
        ParallelRomDownloader.Connector connector=ignored->(HttpURLConnection)new URL(url).openConnection();
        StringBuilder sha=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(DATA))sha.append(String.format(Locale.US,"%02x",b&255));
        try{
            for(int i=0;i<3;i++){
                mode.set(i);starts.clear();AtomicInteger connections=new AtomicInteger();
                File out=tmp.resolve("rom-"+i).toFile();
                ParallelRomDownloader.testDownload("https://test.invalid/rom",out,sha.toString(),DATA.length,DATA.length,(d,t,c)->connections.accumulateAndGet(c,Math::max),connector);
                require(Arrays.equals(DATA,Files.readAllBytes(out.toPath())),"ROM corrupted");
                require(connections.get()==(i==1?1:28),"Wrong connection count: "+connections);
                if(i==0)require(starts.size()==28,"Expected 28 unique range starts");
                if(i==2)require(shortened.get()&&resumed.get(),"Failed range did not resume at its saved offset");
                System.out.println("PASS mode="+i+" connections="+connections.get());
            }
            mode.set(1);
            File bad=tmp.resolve("bad-rom").toFile();boolean rejected=false;
            try{ParallelRomDownloader.testDownload("https://test.invalid/rom",bad,String.join("",Collections.nCopies(64,"0")),DATA.length,DATA.length,(d,t,c)->{},connector);}catch(IOException expected){rejected=true;}
            require(rejected&&!bad.exists(),"Corrupt ROM accepted");
            System.out.println("PASS SHA-256 rejection");
        }finally{
            server.stop(0);threads.shutdownNow();
            try(java.util.stream.Stream<Path> paths=Files.walk(tmp)){for(Path p:paths.sorted(Comparator.reverseOrder()).toArray(Path[]::new))Files.deleteIfExists(p);}
        }
    }
}
