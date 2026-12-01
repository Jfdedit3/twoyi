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
    private TwoyiUi design;
    private LinearLayout header,options,overlay,guestNav;
    private TextView overlayTitle,detail,elapsed,bootLog;
    private final ExecutorService diagnostics=Executors.newSingleThreadExecutor();
    private volatile long bootSince;
    private volatile boolean diagnosticPending;
    private long lastDiagnostic;
    private boolean framesVisible,fullscreen,displayErrorLogged;
    public static boolean hasRom(Context c){return ModernRom.ready(c)||ModernRom.archive(c).isFile();}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        design=new TwoyiUi(this);design.chrome();
        LinearLayout l=design.column();l.setBackgroundColor(TwoyiUi.BG);setContentView(l);
        header=design.row();design.pad(header,12);l.addView(header);
        header.addView(design.button("‹",false,this::onBackPressed),new LinearLayout.LayoutParams(design.dp(48),design.dp(48)));
        LinearLayout identity=design.column();identity.setPadding(design.dp(12),0,0,0);header.addView(identity,new LinearLayout.LayoutParams(0,-2,1));
        identity.addView(design.text("Android 13",21,TwoyiUi.TEXT,true));identity.addView(design.text("LineageOS 20 · Wayondroid",12,TwoyiUi.MUTED,false));
        header.addView(design.button("⋯",false,this::showMenu),new LinearLayout.LayoutParams(design.dp(48),design.dp(48)));
        options=design.column();options.setPadding(design.dp(16),0,design.dp(16),0);l.addView(options);
        LinearLayout config=design.card(options);config.addView(design.text("Configuration de la machine",16,TwoyiUi.TEXT,true));design.gap(config,6);
        config.addView(design.text("ROM 1,16 Go · ARM64 · 28 connexions max.",12,TwoyiUi.MUTED,false));
        gpu=new CheckBox(this);gpu.setText("Accélération GPU expérimentale");gpu.setTextColor(TwoyiUi.TEXT);gpu.setButtonTintList(android.content.res.ColorStateList.valueOf(TwoyiUi.ACCENT));gpu.setChecked(getSharedPreferences("runtime",MODE_PRIVATE).getBoolean("modern_gpu",false));config.addView(gpu);
        gpu.setOnCheckedChangeListener((v,checked)->getSharedPreferences("runtime",MODE_PRIVATE).edit().putBoolean("modern_gpu",checked).apply());
        LinearLayout buttons=design.row();config.addView(buttons);
        download=design.button("Télécharger",false,()->confirm(false));design.weight(buttons,download);
        start=design.button("Démarrer",true,()->confirm(true));design.weight(buttons,start);
        FrameLayout stage=new FrameLayout(this);stage.setBackgroundColor(TwoyiUi.BG);l.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        screen=new SurfaceView(this);screen.setKeepScreenOn(true);stage.addView(screen,new FrameLayout.LayoutParams(-1,-1));
        overlay=design.column();overlay.setGravity(Gravity.CENTER_HORIZONTAL);overlay.setBackgroundColor(TwoyiUi.BG);design.pad(overlay,20);stage.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        TextView emblem=design.text("13",42,TwoyiUi.ACCENT,true);emblem.setGravity(Gravity.CENTER);emblem.setBackground(design.shape(TwoyiUi.CARD,24,TwoyiUi.BORDER));overlay.addView(emblem,new LinearLayout.LayoutParams(design.dp(76),design.dp(76)));design.gap(overlay,14);
        overlayTitle=design.text("Machine Android",24,TwoyiUi.TEXT,true);overlayTitle.setGravity(Gravity.CENTER);overlay.addView(overlayTitle);
        design.gap(overlay,8);status=design.text(hasRom(this)?"ROM disponible · prête à démarrer":"Téléchargez la ROM pour commencer",14,TwoyiUi.MUTED,false);status.setGravity(Gravity.CENTER);overlay.addView(status,new LinearLayout.LayoutParams(-1,-2));
        design.gap(overlay,14);progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(TwoyiUi.ACCENT));progress.setMax(100);progress.setVisibility(View.GONE);overlay.addView(progress,new LinearLayout.LayoutParams(-1,design.dp(8)));
        elapsed=design.text("",12,TwoyiUi.MUTED,false);elapsed.setGravity(Gravity.CENTER);design.gap(overlay,8);overlay.addView(elapsed);
        detail=design.text("Les journaux de démarrage apparaîtront ici.",13,TwoyiUi.MUTED,false);detail.setGravity(Gravity.CENTER);design.gap(overlay,12);overlay.addView(detail);
        ScrollView console=new ScrollView(this);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,0,1);cp.topMargin=design.dp(12);overlay.addView(console,cp);
        bootLog=design.text("",11,TwoyiUi.MUTED,false);bootLog.setTypeface(android.graphics.Typeface.MONOSPACE);design.pad(bootLog,12);bootLog.setBackground(design.shape(TwoyiUi.CARD,12,TwoyiUi.BORDER));console.addView(bootLog);
        stop=design.button("Arrêter",false,this::stopEngine);design.add(overlay,stop);
        guestNav=design.row();guestNav.setBackgroundColor(TwoyiUi.BG);design.pad(guestNav,4);l.addView(guestNav);guestNav.setVisibility(View.GONE);
        design.weight(guestNav,design.button("‹ Retour",false,()->guestKey(KeyEvent.KEYCODE_BACK)));
        design.weight(guestNav,design.button("Accueil",false,()->guestKey(KeyEvent.KEYCODE_HOME)));
        design.weight(guestNav,design.button("Récents",false,()->guestKey(KeyEvent.KEYCODE_APP_SWITCH)));
        design.weight(guestNav,design.button("⋯",false,this::showMenu));
        screen.getHolder().addCallback(new SurfaceHolder.Callback(){
            public void surfaceCreated(SurfaceHolder h){attach();}
            public void surfaceChanged(SurfaceHolder h,int f,int w,int hgt){attach();}
            public void surfaceDestroyed(SurfaceHolder h){detach();}
        });
        screen.setOnTouchListener((v,e)->{ModernHelper h=helper;if(h==null||screen.getWidth()==0||screen.getHeight()==0)return true;
            StringBuilder s=new StringBuilder("touch ").append(e.getActionMasked()).append(' ').append(e.getActionIndex()).append(' ').append(e.getPointerCount());
            for(int i=0;i<e.getPointerCount();i++){s.append(' ').append(e.getPointerId(i)).append(' ').append(String.format(Locale.ROOT,"%.4f %.4f",Math.max(0,Math.min(1,e.getX(i)/screen.getWidth())),Math.max(0,Math.min(1,e.getY(i)/screen.getHeight()))));}
            String data=s.toString();try{input.execute(()->h.send("agent_send",ID,data));}catch(RejectedExecutionException ignored){}return true;});
        refresh();ui.postDelayed(poll,500);
        if(getIntent().getBooleanExtra("autoStart",false))confirm(true);
    }
    private void refresh(){
        if(closing)return;
        boolean active=busy||starting||running||helper!=null;
        options.setVisibility(active?View.GONE:View.VISIBLE);
        download.setEnabled(!active&&!hasRom(this));download.setText(hasRom(this)?"ROM disponible":"Télécharger");
        start.setEnabled(!active);stop.setEnabled(active);stop.setVisibility(active?View.VISIBLE:View.GONE);gpu.setEnabled(!active);
        if(!active&&!framesVisible){progress.setVisibility(View.GONE);header.setVisibility(View.VISIBLE);guestNav.setVisibility(View.GONE);}
        if(active&&!framesVisible)progress.setVisibility(View.VISIBLE);
    }
    private void guestKey(int key){ModernHelper h=helper;if(h!=null)try{input.execute(()->{h.send("agent_send",ID,"key "+key+" 1");h.send("agent_send",ID,"key "+key+" 0");});}catch(RejectedExecutionException ignored){}}
    private void showMenu(){
        String[] items=framesVisible?new String[]{fullscreen?"Quitter le plein écran":"Plein écran","Exporter le diagnostic","Arrêter la machine"}:new String[]{"Exporter le diagnostic","Arrêter la machine"};
        new AlertDialog.Builder(this).setTitle("Machine Android 13").setItems(items,(d,i)->{
            if(framesVisible&&i==0){fullscreen=!fullscreen;applyFullscreen();return;}
            if((framesVisible?i-1:i)==0)exportLog();else stopEngine();
        }).show();
    }
    private void applyFullscreen(){header.setVisibility(fullscreen&&framesVisible?View.GONE:View.VISIBLE);getWindow().getDecorView().setSystemUiVisibility(fullscreen&&framesVisible?5894:0);}
    private void showGuest(){if(framesVisible)return;framesVisible=true;overlay.setVisibility(View.GONE);options.setVisibility(View.GONE);guestNav.setVisibility(View.VISIBLE);fullscreen=true;applyFullscreen();}
    private void showBoot(){framesVisible=false;fullscreen=false;applyFullscreen();overlay.setVisibility(View.VISIBLE);guestNav.setVisibility(View.GONE);}
    private void confirm(boolean boot){
        if(busy||running||starting||helper!=null)return;
        if(hasRom(this)){if(boot)begin(true);return;}
        new AlertDialog.Builder(this).setTitle("Download Android 13 ROM").setMessage("Download the preconfigured Wayondroid LineageOS 20 .vrom directly (1.16 GB), using up to 28 parallel connections, then verify SHA-256. Several GB of free storage needed. No browser or separate APK.").setPositiveButton("Download",(d,w)->begin(boot)).setNegativeButton("Cancel",null).show();
    }
    private void update(String s,long done,long total){ui.post(()->{if(closing)return;status.setText(s+(total>0?" · "+(done*100/total)+"%":""));progress.setVisibility(View.VISIBLE);progress.setIndeterminate(total<=0);if(total>0)progress.setProgress((int)(done*100/total));if(s.startsWith("Failed:")||s.startsWith("Guest error")||s.startsWith("Engine stopped")){showBoot();overlayTitle.setText("Démarrage interrompu");detail.setText("Exportez le diagnostic pour identifier la cause.");}});}
    private void begin(boolean boot){
        busy=true;showBoot();bootSince=0;displayErrorLogged=false;bootLog.setText("");overlayTitle.setText("Préparation");detail.setText("Vérification de la ROM et des fichiers système.");refresh();boolean useGpu=gpu.isChecked();int fps=Math.min(60,getSharedPreferences("runtime",MODE_PRIVATE).getInt("fps",60));int width=720,height=1280;
        job=work.submit(()->{try{
            if(!boot){ModernRom.download(this,this::update);update("Android 13 ROM verified",1,1);return;}
            ModernRom.prepare(this,this::update);if(Thread.currentThread().isInterrupted())return;
            update("Starting Android 13 rootless engine",0,0);
            File executable=new File(getApplicationInfo().nativeLibraryDir,"libvine_helper.so");
            if(!executable.isFile())throw new IOException("Wayondroid engine missing");
            ModernHelper h=new ModernHelper(executable,ModernRom.base(this),new File(getCacheDir(),"modern-engine.log"),(event,args)->{
                if(event.equals("state")&&args.length>=2&&ID.equals(args[0])){
                    if(args[1].equals("running")){starting=false;running=true;update("Android démarré · attente de la première image",0,0);ui.post(this::refresh);}
                    else if(args[1].equals("error")||args[1].equals("stopped")){starting=false;running=false;update("Guest "+args[1]+(args.length>2?": "+args[2]:""),1,1);ui.post(this::refresh);}
                }else if(event.equals("helper_exit")){starting=false;running=false;update("Engine stopped; export logs for details",1,1);ui.post(this::refresh);}
            });
            helper=h;starting=true;bootSince=SystemClock.elapsedRealtime();h.awaitReady();ui.post(()->{overlayTitle.setText("Démarrage d’Android");refresh();});
            h.request(180,"start",ID,ModernRom.guest(this).getAbsolutePath(),"ram_mb=3072","width="+width,"height="+height,"dpi=240","refresh="+fps,"boot_timeout=300","graphics="+(useGpu?"gfxstream":"cpu"));
            if(!running)update("Initialisation du système Android",0,0);
        }catch(Exception e){android.util.Log.e("TwoyiModern","Android 13",e);try(FileWriter w=new FileWriter(new File(getCacheDir(),"modern-engine.log"),true)){w.write("\n"+e+"\n");}catch(IOException ignored){}update("Failed: "+e.getMessage(),1,1);ModernHelper h=helper;if(h!=null){h.close();helper=null;}starting=false;running=false;}
        finally{busy=false;ui.post(this::refresh);}});
    }
    private final Runnable poll=new Runnable(){public void run(){
        if(closing)return;attach();
        if(bootSince>0&&!framesVisible&&(starting||running)){
            long seconds=(SystemClock.elapsedRealtime()-bootSince)/1000;
            elapsed.setText(String.format(Locale.ROOT,"Temps écoulé · %02d:%02d",seconds/60,seconds%60));
            if(!starting&&running)detail.setText("Android démarré. En attente de la première image.");
            else if(starting)detail.setText(seconds>=120?"Démarrage long. Consultez les journaux ci-dessous.":"Initialisation de Binder et des services Android.");
        }
        long now=SystemClock.elapsedRealtime();
        if(helper!=null&&!diagnosticPending&&!framesVisible&&now-lastDiagnostic>=2500){
            lastDiagnostic=now;diagnosticPending=true;
            try{diagnostics.execute(()->{try{
                String log=readBootTail();
                ui.post(()->{if(!closing)bootLog.setText(log.isEmpty()?"En attente des premiers journaux…":log);});
            }finally{diagnosticPending=false;}});}catch(RejectedExecutionException e){diagnosticPending=false;}
        }
        ui.postDelayed(this,500);
    }};
    private String readBootTail(){
        File root=ModernRom.guest(this);StringBuilder out=new StringBuilder();
        for(String name:new String[]{"rootless/logs/prepare.log","rootless/logs/init.log","rootless/logs/binderd.log","rootless/logs/vine_wl.log","rootless/rootfs/dev/kmsg","logs/init.log"}){
            String tail=tail(new File(root,name),2048);
            if(!tail.isEmpty())out.append(name).append("\n").append(tail).append("\n");
        }
        String host=tail(new File(getCacheDir(),"modern-engine.log"),2048);
        if(!host.isEmpty())out.append("Moteur hôte\n").append(host);
        String result=out.toString();return result.length()>9000?result.substring(result.length()-9000):result;
    }
    private static String tail(File f,int bytes){
        if(!f.isFile())return "";
        try(RandomAccessFile r=new RandomAccessFile(f,"r")){int n=(int)Math.min(r.length(),bytes);byte[] b=new byte[n];r.seek(r.length()-n);r.readFully(b);return new String(b,java.nio.charset.StandardCharsets.UTF_8).replace((char)0,'\n').trim();}
        catch(IOException e){return "";}
    }
    private void attach(){
        if(helper==null||!screen.getHolder().getSurface().isValid())return;
        try{
            if(display==0){File fb=new File(ModernRom.guest(this),"shared/vinefb");if(!fb.exists())return;display=VineBridge.open(fb.getAbsolutePath());if(display==0)return;VineBridge.rate(display,Math.min(60,getSharedPreferences("runtime",MODE_PRIVATE).getInt("fps",60)));}
            if(!attached){VineBridge.attach(display,screen.getHolder().getSurface());attached=VineBridge.start(display);}
            if(attached){long[] info=VineBridge.info(display);if(info!=null&&info.length>=6&&info[5]>0)showGuest();}
        }catch(Throwable e){if(!displayErrorLogged){displayErrorLogged=true;android.util.Log.e("TwoyiModern","Display",e);try(FileWriter w=new FileWriter(new File(getCacheDir(),"modern-engine.log"),true)){w.write("\nDisplay: "+e+"\n");}catch(IOException ignored){}}}
    }
    private boolean attached;
    private void detach(){if(display!=0&&attached){try{VineBridge.detach(display);}catch(Throwable ignored){}attached=false;}}
    private void closeDisplay(){detach();if(display!=0){try{VineBridge.stop(display);VineBridge.close(display);}catch(Throwable ignored){}display=0;}}
    private void stopEngine(){
        if(job!=null&&busy)job.cancel(true);
        closeDisplay();showBoot();busy=true;refresh();
        work.submit(()->{ModernHelper h=helper;if(h!=null){try{h.request(30,"stop",ID);h.request(8,"quit");}catch(Exception ignored){}finally{h.close();helper=null;}}starting=false;running=false;busy=false;bootSince=0;update("Machine arrêtée",1,1);ui.post(()->{overlayTitle.setText("Machine Android");detail.setText("La machine peut être redémarrée.");elapsed.setText("");refresh();});});
    }
    private void exportLog(){
        Toast.makeText(this,"Préparation du diagnostic…",Toast.LENGTH_SHORT).show();
        try{diagnostics.execute(()->{
            File file=new File(getCacheDir(),"twoyi-android13-diagnostic.txt");
            try(PrintWriter out=new PrintWriter(new OutputStreamWriter(new FileOutputStream(file),java.nio.charset.StandardCharsets.UTF_8))){
                out.println("Twoyi "+BuildConfig.VERSION_NAME+" / "+android.os.Build.MODEL+" / Android "+android.os.Build.VERSION.RELEASE);
                out.println("GPU: "+getSharedPreferences("runtime",MODE_PRIVATE).getBoolean("modern_gpu",false));
                out.println(readBootTail());ModernHelper h=helper;
                if(h!=null&&!h.exited)try{out.println(h.request(12,"diag",ID));}catch(Exception e){out.println("Engine diagnostic: "+e);}
                out.println("\nHost engine tail:\n"+tail(new File(getCacheDir(),"modern-engine.log"),65536));
            }catch(IOException e){ui.post(()->Toast.makeText(this,e.toString(),Toast.LENGTH_LONG).show());return;}
            ui.post(()->{if(closing)return;try{
                android.net.Uri uri=androidx.core.content.FileProvider.getUriForFile(this,"io.twoyi.fileprovider",file);
                Intent i=new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(Intent.createChooser(i,"Partager le diagnostic Twoyi"));
            }catch(Exception e){Toast.makeText(this,e.toString(),Toast.LENGTH_LONG).show();}});
        });}catch(RejectedExecutionException ignored){}
    }
    @Override public void onBackPressed(){if(framesVisible){guestKey(KeyEvent.KEYCODE_BACK);return;}if(running||starting||busy||helper!=null)new AlertDialog.Builder(this).setMessage("Stop Android 13 before leaving?").setPositiveButton("Stop",(d,w)->{stopEngine();finish();}).setNegativeButton("Cancel",null).show();else finish();}
    @Override protected void onDestroy(){closing=true;ui.removeCallbacks(poll);closeDisplay();if(job!=null)job.cancel(true);ModernHelper h=helper;if(h!=null){h.send("stop",ID);h.send("quit");h.close();helper=null;}work.shutdownNow();input.shutdownNow();diagnostics.shutdownNow();super.onDestroy();}
}
