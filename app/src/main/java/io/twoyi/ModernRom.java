/* SPDX-License-Identifier: GPL-3.0-only */
package io.twoyi;
import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.zip.*;
import org.json.JSONObject;

final class ModernRom {
    static final String URL="https://github.com/yoro1836/wayondroid/releases/download/rom-GAPPS/waydroid-lineage20-gapps.vrom";
    static final String SHA="2c5fed8e18a9c8b5857c12bc4f0b564a7501df1ba02163c7cd052bbe6a48cc57";
    static final long BYTES=1157079790L;
    interface Progress {void update(String stage,long done,long total);}
    static File base(Context c){return new File(c.getFilesDir(),"modern");}
    static File guest(Context c){return new File(base(c),"android13");}
    static File archive(Context c){return new File(base(c),"lineage20.vrom");}
    static boolean ready(Context c){File d=guest(c);return new File(d,"prepared").isFile()&&new File(d,"system.img").isFile()&&new File(d,"vendor.img").isFile();}
    static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(java.util.Locale.US,"%02x",v&255));return s.toString();}
    static String hash(File f)throws Exception{MessageDigest md=MessageDigest.getInstance("SHA-256");try(InputStream in=new BufferedInputStream(new FileInputStream(f))){byte[] b=new byte[1<<20];int n;while((n=in.read(b))!=-1)md.update(b,0,n);}return hex(md.digest());}
    static synchronized void download(Context c,Progress cb)throws Exception{
        File root=base(c);if(!root.isDirectory()&&!root.mkdirs())throw new IOException("Cannot create storage");
        File dst=archive(c),part=new File(root,"lineage20.vrom.part");
        if(dst.isFile()&&dst.length()==BYTES&&SHA.equals(hash(dst)))return;
        if(root.getUsableSpace()<BYTES+100000000L)throw new IOException("Not enough storage for ROM");
        HttpURLConnection conn=null;
        try{
            URL u=new URL(URL);
            for(int hop=0;hop<8;hop++){
                if(!"https".equals(u.getProtocol()))throw new IOException("Insecure redirect");
                conn=(HttpURLConnection)u.openConnection();conn.setInstanceFollowRedirects(false);conn.setConnectTimeout(20000);conn.setReadTimeout(60000);
                int status=conn.getResponseCode();
                if(status>=300&&status<400){String next=conn.getHeaderField("Location");conn.disconnect();conn=null;if(next==null)throw new IOException("No redirect URL");u=new URL(u,next);continue;}
                if(status!=200)throw new IOException("HTTP "+status);
                long total=conn.getContentLengthLong();if(total>0&&total!=BYTES)throw new IOException("Unexpected ROM size");
                MessageDigest md=MessageDigest.getInstance("SHA-256");long done=0,last=0;
                try(InputStream in=new BufferedInputStream(conn.getInputStream());OutputStream out=new BufferedOutputStream(new FileOutputStream(part))){
                    byte[] b=new byte[1<<20];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");done+=n;if(done>BYTES)throw new IOException("Oversized ROM");md.update(b,0,n);out.write(b,0,n);if(done-last>=4L*1024*1024){cb.update("Downloading Android 13",done,BYTES);last=done;}}
                }
                if(done!=BYTES||!SHA.equals(hex(md.digest())))throw new IOException("ROM integrity check failed");
                Files.move(part.toPath(),dst.toPath(),StandardCopyOption.REPLACE_EXISTING);cb.update("ROM verified",done,BYTES);return;
            }
            throw new IOException("Too many redirects");
        }finally{if(conn!=null)conn.disconnect();part.delete();}
    }
    static synchronized void prepare(Context c,Progress cb)throws Exception{
        if(ready(c))return;
        download(c,cb);
        File d=guest(c);if(!d.isDirectory()&&!d.mkdirs())throw new IOException("Cannot create guest");
        try(ZipFile zip=new ZipFile(archive(c))){
            ZipEntry manifest=zip.getEntry("manifest.json"),system=zip.getEntry("system.img"),vendor=zip.getEntry("vendor.img");
            if(manifest==null||manifest.getSize()>1024*1024||system==null||vendor==null||system.getSize()<=0||vendor.getSize()<=0)throw new IOException("Invalid Wayondroid ROM");
            long total=system.getSize()+vendor.getSize(),done=0;
            if(total>12L*1024*1024*1024||d.getUsableSpace()<total*2+1000000000L)throw new IOException("Not enough free storage for images and rootfs");
            String manifestText;try(InputStream in=zip.getInputStream(manifest);ByteArrayOutputStream o=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1){if(o.size()+n>1024*1024)throw new IOException("Manifest too large");o.write(b,0,n);}manifestText=o.toString("UTF-8");}
            JSONObject sums=new JSONObject(manifestText).optJSONObject("sha256");
            for(ZipEntry entry:new ZipEntry[]{system,vendor}){
                String name=entry.getName();File part=new File(d,name+".part"),target=new File(d,name);MessageDigest md=MessageDigest.getInstance("SHA-256");long count=0,last=0;
                try(InputStream in=zip.getInputStream(entry);OutputStream out=new BufferedOutputStream(new FileOutputStream(part))){
                    byte[] b=new byte[1<<20];int n;while((n=in.read(b))!=-1){if(Thread.currentThread().isInterrupted())throw new InterruptedIOException("Cancelled");count+=n;done+=n;if(count>entry.getSize())throw new IOException("Image too large");md.update(b,0,n);out.write(b,0,n);if(done-last>8L*1024*1024){cb.update("Extracting "+name,done,total);last=done;}}
                }
                if(count!=entry.getSize()||(sums!=null&&sums.has(name)&&!sums.getString(name).equalsIgnoreCase(hex(md.digest())))){part.delete();throw new IOException(name+" integrity check failed");}
                Files.move(part.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
            }
            Files.write(new File(d,"manifest.json").toPath(),manifestText.getBytes("UTF-8"));
            Files.write(new File(d,"prepared").toPath(),SHA.getBytes("US-ASCII"));
        }
    }
}
