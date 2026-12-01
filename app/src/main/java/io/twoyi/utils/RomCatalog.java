/* MPL-2.0 */
package io.twoyi.utils;
import android.content.Context;
import android.net.Uri;
import android.util.Log;
import com.hzy.libp7zip.P7ZipApi;
import org.apache.commons.compress.archivers.sevenz.*;
import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Properties;
public final class RomCatalog {
    private static File profiles(Context c){return new File(c.getDataDir(),"profiles");}
    private static File profile(Context c,int sdk){return new File(profiles(c),"api-"+sdk);}
    private static File archive(Context c,int sdk){return new File(c.getFilesDir(),"rom-api-"+sdk+".7z");}
    private static int sdk(File root){
        for(String name:new String[]{"system/build.prop","system/system/build.prop","system/etc/build.prop","vendor/build.prop"}){
            try(InputStream in=new FileInputStream(new File(root,name))){
                Properties p=new Properties();p.load(in);int n=Integer.parseInt(p.getProperty("ro.build.version.sdk",p.getProperty("ro.system.build.version.sdk","")).trim());if(n>=27&&n<=36)return n;
            }catch(Exception ignored){}
        }return -1;
    }
    public static int activeSdk(Context c){return sdk(RomManager.getRootfsDir(c));}
    private static boolean bundled(Context c){try(InputStream in=c.getAssets().open("rootfs.7z")){return true;}catch(IOException e){return false;}}
    public static boolean available(Context c,int sdk){return activeSdk(c)==sdk||new File(profile(c,sdk),"init").isFile()||archive(c,sdk).isFile()||(sdk==27&&bundled(c));}
    private static void copy(InputStream in,File out)throws IOException{if(in==null)throw new IOException("Cannot open archive");try(InputStream src=in;OutputStream dst=new BufferedOutputStream(new FileOutputStream(out))){byte[] b=new byte[1024*1024];int n;while((n=src.read(b))!=-1)dst.write(b,0,n);}}
    private static void inspect(File file)throws IOException{
        boolean init=false;try(SevenZFile z=new SevenZFile(file)){SevenZArchiveEntry e;while((e=z.getNextEntry())!=null){
            String name=e.getName().replace('\\','/');
            if(!(name.equals("rootfs")||name.startsWith("rootfs/")))throw new IOException("Unexpected archive path: "+name);
            for(String part:name.split("/"))if(part.equals(".."))throw new IOException("Unsafe archive path");
            if(name.equals("rootfs/init"))init=true;
        }}if(!init)throw new IOException("Missing rootfs/init");
    }
    private static void remove(File file)throws IOException{if(!Files.exists(file.toPath(),LinkOption.NOFOLLOW_LINKS))return;Files.walkFileTree(file.toPath(),new SimpleFileVisitor<Path>(){
        @Override public FileVisitResult visitFile(Path p,BasicFileAttributes a)throws IOException{Files.delete(p);return FileVisitResult.CONTINUE;}
        @Override public FileVisitResult postVisitDirectory(Path p,IOException e)throws IOException{if(e!=null)throw e;Files.delete(p);return FileVisitResult.CONTINUE;}
    });}
    public interface Progress { void update(long bytes,long total); }
    private static String hash(File file)throws IOException{
        try{
            java.security.MessageDigest md=java.security.MessageDigest.getInstance("SHA-256");
            try(InputStream in=new BufferedInputStream(new FileInputStream(file))){
                byte[] b=new byte[1024*1024];int n;while((n=in.read(b))!=-1)md.update(b,0,n);
            }
            StringBuilder hex=new StringBuilder();for(byte v:md.digest())hex.append(String.format(java.util.Locale.US,"%02x",v&255));return hex.toString();
        }catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
    }
    public static synchronized void downloadFactory(Context c,Progress progress)throws IOException{
        String expected;
        try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getAssets().open("factory-rom.sha256"),java.nio.charset.StandardCharsets.US_ASCII))){
            expected=r.readLine();
        }
        downloadRom(c,27,"https://github.com/Jfdedit3/twoyi/releases/download/rom-8.1-upstream-0.5.4/rootfs-android-8.1-arm64.7z",expected,progress);
    }
    public static synchronized void downloadRom(Context c,int api,String link,String expected,Progress progress)throws IOException{
        if(api<27||api>36)throw new IOException("Invalid Android API");
        if(!new java.net.URL(link).getPath().toLowerCase(java.util.Locale.US).endsWith(".7z"))throw new IOException("Only direct .7z ROM links are supported");
        File target=archive(c,api);
        File staged=new File(c.getFilesDir(),target.getName()+".verified-download");
        ParallelRomDownloader.download(link,staged,expected,-1,8L*1024*1024*1024,(done,total,connections)->progress.update(done,total));
        try{
            try(InputStream in=new FileInputStream(staged)){
                byte[] magic=new byte[6];new DataInputStream(in).readFully(magic);
                if(!java.util.Arrays.equals(magic,new byte[]{0x37,0x7a,(byte)0xbc,(byte)0xaf,0x27,0x1c}))throw new IOException("Downloaded file is not a 7z ROM");
            }
            inspect(staged);
            Files.move(staged.toPath(),target.toPath(),StandardCopyOption.REPLACE_EXISTING);
            Log.i("TwoyiROM","ROM downloaded and verified for requested API "+api+"; boot unverified");
        }finally{staged.delete();}
    }
    public static synchronized void importRom(Context c,Uri uri,int sdk)throws IOException{if(sdk<27||sdk>36)throw new IOException("Invalid API");File temp=File.createTempFile("rom-import-",".7z",c.getFilesDir());
        try{copy(c.getContentResolver().openInputStream(uri),temp);inspect(temp);Files.move(temp.toPath(),archive(c,sdk).toPath(),StandardCopyOption.REPLACE_EXISTING);}finally{temp.delete();}
    }
    public static synchronized void activate(Context c,int api)throws IOException{
        if(api<27||api>36)throw new IOException("Invalid API");File active=RomManager.getRootfsDir(c);
        if(activeSdk(c)==api&&new File(active,"init").isFile()){configure(c);return;}
        File target=profile(c,api);
        if(!new File(target,"init").isFile()){
            File input=archive(c,api),bundle=null,stage=null;
            try{
                if(!input.isFile()&&api==27){
                    if(bundled(c)){bundle=File.createTempFile("factory-",".7z",c.getCacheDir());copy(c.getAssets().open("rootfs.7z"),bundle);input=bundle;}
                    else throw new IOException("Download the official Android 8.1 ROM first");
                }
                if(!input.isFile())throw new IOException("ROM not imported");
                stage=Files.createTempDirectory(c.getDataDir().toPath(),"rom-stage-").toFile();inspect(input);
                int rc=P7ZipApi.executeCommand("7z x -mmt=4 -aoa '"+input.getAbsolutePath()+"' '-o"+stage.getAbsolutePath()+"'");
                target=new File(stage,"rootfs");if(rc!=0||!new File(target,"init").isFile())throw new IOException("Extraction failed: "+rc);
                int found=sdk(target);if(found!=api)throw new IOException("ROM API "+found+" does not match "+api);
                if(!new File(target,"init").canExecute())new File(target,"init").setExecutable(true,true);
                install(c,active,target);RomManager.initRootfs(c);
            }finally{if(stage!=null)remove(stage);if(bundle!=null)bundle.delete();}
        }else{if(sdk(target)!=api)throw new IOException("Saved profile mismatch");install(c,active,target);}
        configure(c);
    }
    private static void install(Context c,File active,File target)throws IOException{
        File dir=profiles(c);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cannot create profiles");File backup=null;
        if(new File(active,"init").isFile()){int old=sdk(active);backup=old<0?new File(dir,"unknown-"+System.currentTimeMillis()):profile(c,old);
            if(backup.exists())throw new IOException("Profile conflict; no data replaced");Files.move(active.toPath(),backup.toPath());
        }else remove(active);
        try{Files.move(target.toPath(),active.toPath());}catch(IOException e){if(backup!=null)Files.move(backup.toPath(),active.toPath());throw e;}
        Log.i("TwoyiROM","Active API="+sdk(active));
    }
    private static void configure(Context c){RomManager.prepareRuntimeDirs(c);AppKV.setBooleanConfig(c,AppKV.SHOULD_USE_THIRD_PARTY_ROM,true);AppKV.setBooleanConfig(c,AppKV.FORCE_ROM_BE_RE_INSTALL,false);}
}
