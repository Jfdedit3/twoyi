/* SPDX-License-Identifier: GPL-3.0-only */
package io.twoyi;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.Locale;
import java.util.concurrent.*;

public final class ModernAndroidActivity extends Activity {
    private static final String ID="android13";
    private final ExecutorService work=Executors.newSingleThreadExecutor();
    private final ExecutorService input=Executors.newSingleThreadExecutor();
    private final Handler ui=new Handler(Looper.getMainLooper());
    private volatile ModernHelper helper;
    private volatile boolean busy,running,closing,starting;
    private long display;
    private SurfaceView screen;
    private TextView status;
    private ProgressBar progress;
    private CheckBox gpu;
    private Button download,start,stop;
    private Future<?> job;
    public static boolean hasRom(Context c){return ModernRom.ready(c)||ModernRom.archive(c).isFile();}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout l=new LinearLayout(this);l.setOrientation(1);setContentView(l);
        status=new TextView(this);status.setPadding(12,12,12,12);status.setText("Android 13 · LineageOS 20 · 1.16 GB ROM · experimental");l.addView(status);
        progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(100);l.addView(progress);
        gpu=new CheckBox(this);gpu.setText("GPU gfxstream (experimental; disable if black screen)");gpu.setChecked(false);l.addView(gpu);
        LinearLayout buttons=new LinearLayout(this);l.addView(buttons);
        download=new Button(this);download.setText("Download ROM");buttons.addView(download,new LinearLayout.LayoutParams(0,-2,1));
        start=new Button(this);start.setText("Start");buttons.addView(start,new LinearLayout.LayoutParams(0,-2,1));
        stop=new Button(this);stop.setText("Stop");buttons.addView(stop,new LinearLayout.LayoutParams(0,-2,1));
        Button logs=new Button(this);logs.setText("Export engine log");l.addView(logs);logs.setOnClickListener(v->exportLog());
        screen=new SurfaceView(this);l.addView(screen,new LinearLayout.LayoutParams(-1,0,1));
        screen.getHolder().addCallback(new SurfaceHolder.Callback(){
            public void surfaceCreated(SurfaceHolder h){attach();}
            public void surfaceChanged(SurfaceHolder h,int f,int w,int hgt){attach();}
            public void surfaceDestroyed(SurfaceHolder h){detach();}
        });
        screen.setOnTouchListener((v,e)->{ModernHelper h=helper;if(h==null||screen.getWidth()==0||screen.getHeight()==0)return true;
            StringBuilder s=new StringBuilder("touch ").append(e.getActionMasked()).append(' ').append(e.getActionIndex()).append(' ').append(e.getPointerCount());
            for(int i=0;i<e.getPointerCount();i++){s.append(' ').append(e.getPointerId(i)).append(' ').append(String.format(Locale.ROOT,"%.4f %.4f",Math.max(0,Math.min(1,e.getX(i)/screen.getWidth())),Math.max(0,Math.min(1,e.getY(i)/screen.getHeight()))));}
            String data=s.toString();try{input.execute(()->h.send("agent_send",ID,data));}catch(RejectedExecutionException ignored){}return true;});
        download.setOnClickListener(v->confirm(false));start.setOnClickListener(v->confirm(true));stop.setOnClickListener(v->stopEngine());
        refresh();ui.postDelayed(poll,500);
        if(getIntent().getBooleanExtra("autoStart",false))confirm(true);
    }
    private void refresh(){download.setEnabled(!busy&&!running&&!starting&&!hasRom(this));start.setEnabled(!busy&&!running&&!starting&&helper==null);stop.setEnabled(busy||running||starting||helper!=null);gpu.setEnabled(!busy&&!running&&!starting&&helper==null);}
    private void confirm(boolean boot){
        if(busy||running||starting||helper!=null)return;
        if(hasRom(this)){if(boot)begin(true);return;}
        new AlertDialog.Builder(this).setTitle("Download Android 13 ROM").setMessage("Download the preconfigured Wayondroid LineageOS 20 .vrom directly (1.16 GB), using up to 28 parallel connections, then verify SHA-256. Several GB of free storage needed. No browser or separate APK.").setPositiveButton("Download",(d,w)->begin(boot)).setNegativeButton("Cancel",null).show();
    }
    private void update(String s,long done,long total){ui.post(()->{if(closing)return;status.setText(s+(total>0?" · "+(done*100/total)+"%":""));progress.setIndeterminate(total<=0);if(total>0)progress.setProgress((int)(done*100/total));});}
    private void begin(boolean boot){
        busy=true;refresh();boolean useGpu=gpu.isChecked();int fps=Math.min(60,getSharedPreferences("runtime",MODE_PRIVATE).getInt("fps",60));int width=720,height=1280;
        job=work.submit(()->{try{
            if(!boot){ModernRom.download(this,this::update);update("Android 13 ROM verified",1,1);return;}
            ModernRom.prepare(this,this::update);if(Thread.currentThread().isInterrupted())return;
            update("Starting Android 13 rootless engine",0,0);
            File executable=new File(getApplicationInfo().nativeLibraryDir,"libvine_helper.so");
            if(!executable.isFile())throw new IOException("Wayondroid engine missing");
            ModernHelper h=new ModernHelper(executable,ModernRom.base(this),new File(getCacheDir(),"modern-engine.log"),(event,args)->{
                if(event.equals("state")&&args.length>=2&&ID.equals(args[0])){
                    if(args[1].equals("running")){starting=false;running=true;update("Android 13 running",1,1);ui.post(this::refresh);}
                    else if(args[1].equals("error")||args[1].equals("stopped")){starting=false;running=false;update("Guest "+args[1]+(args.length>2?": "+args[2]:""),1,1);ui.post(this::refresh);}
                }else if(event.equals("helper_exit")){starting=false;running=false;update("Engine stopped; export logs for details",1,1);ui.post(this::refresh);}
            });
            helper=h;starting=true;h.awaitReady();
            h.request(180,"start",ID,ModernRom.guest(this).getAbsolutePath(),"ram_mb=3072","width="+width,"height="+height,"dpi=240","refresh="+fps,"boot_timeout=300","graphics="+(useGpu?"gfxstream":"cpu"));
            if(!running)update("Guest starting · first boot can take several minutes",0,0);
        }catch(Exception e){android.util.Log.e("TwoyiModern","Android 13",e);try(FileWriter w=new FileWriter(new File(getCacheDir(),"modern-engine.log"),true)){w.write("\n"+e+"\n");}catch(IOException ignored){}update("Failed: "+e.getMessage(),1,1);ModernHelper h=helper;if(h!=null){h.close();helper=null;}starting=false;running=false;}
        finally{busy=false;ui.post(this::refresh);}});
    }
    private final Runnable poll=new Runnable(){public void run(){if(closing)return;attach();ui.postDelayed(this,500);}};
    private void attach(){if(helper==null||!screen.getHolder().getSurface().isValid())return;
        try{if(display==0){File fb=new File(ModernRom.guest(this),"shared/vinefb");if(!fb.exists())return;display=VineBridge.open(fb.getAbsolutePath());if(display==0)return;VineBridge.rate(display,Math.min(60,getSharedPreferences("runtime",MODE_PRIVATE).getInt("fps",60)));}if(!attached){VineBridge.attach(display,screen.getHolder().getSurface());VineBridge.start(display);attached=true;}}catch(Throwable e){android.util.Log.e("TwoyiModern","Display",e);}
    }
    private boolean attached;
    private void detach(){if(display!=0&&attached){try{VineBridge.detach(display);}catch(Throwable ignored){}attached=false;}}
    private void closeDisplay(){detach();if(display!=0){try{VineBridge.stop(display);VineBridge.close(display);}catch(Throwable ignored){}display=0;}}
    private void stopEngine(){
        if(job!=null&&busy)job.cancel(true);
        closeDisplay();busy=true;refresh();
        work.submit(()->{ModernHelper h=helper;if(h!=null){try{h.request(30,"stop",ID);h.request(8,"quit");}catch(Exception ignored){}finally{h.close();helper=null;}}starting=false;running=false;busy=false;update("Stopped",1,1);ui.post(this::refresh);});
    }
    private void exportLog(){File file=new File(getCacheDir(),"modern-engine.log");if(!file.isFile()){Toast.makeText(this,"No engine log yet",Toast.LENGTH_SHORT).show();return;}try{
        android.net.Uri uri=androidx.core.content.FileProvider.getUriForFile(this,"io.twoyi.fileprovider",file);
        Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(i,"Share engine log"));
    }catch(Exception e){Toast.makeText(this,e.toString(),Toast.LENGTH_LONG).show();}}
    @Override public void onBackPressed(){if(running||starting||busy||helper!=null)new AlertDialog.Builder(this).setMessage("Stop Android 13 before leaving?").setPositiveButton("Stop",(d,w)->{stopEngine();finish();}).setNegativeButton("Cancel",null).show();else finish();}
    @Override protected void onDestroy(){closing=true;ui.removeCallbacks(poll);closeDisplay();if(job!=null)job.cancel(true);ModernHelper h=helper;if(h!=null){h.send("stop",ID);h.send("quit");h.close();helper=null;}work.shutdownNow();input.shutdownNow();super.onDestroy();}
}
