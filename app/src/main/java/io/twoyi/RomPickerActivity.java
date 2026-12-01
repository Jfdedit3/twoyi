/* MPL-2.0 */
package io.twoyi;
import android.app.*;
import android.content.Intent;
import android.os.*;
import android.widget.*;
import android.view.View;
import android.util.Log;
import io.twoyi.utils.RomCatalog;
import io.twoyi.ui.SettingsActivity;

public class RomPickerActivity extends Activity {
    private static final int IMPORT=440;
    private static final int[] SDKS={27,28,29,30,31,32,33,34,35,36};
    private static final String[] NAMES={"8.1","9","10","11","12","12L","13","14","15","16"};
    private LinearLayout layout; private TextView status; private Spinner versions; private boolean busy;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(Render2Activity.hasLaunched || TwoyiStatusManager.getInstance().isStarted()){startActivity(new Intent(this,Render2Activity.class));finish();return;}
        ScrollView scroll=new ScrollView(this);layout=new LinearLayout(this);layout.setOrientation(1);
        int p=(int)(20*getResources().getDisplayMetrics().density);layout.setPadding(p,p,p,p);scroll.addView(layout);setContentView(scroll);
        TextView title=new TextView(this);title.setText("Twoyi • Android manager");title.setTextSize(25);layout.addView(title);
        status=new TextView(this);layout.addView(status);versions=new Spinner(this);layout.addView(versions);refresh();
        Spinner fps=new Spinner(this);layout.addView(fps);String[] speeds={"30 FPS","45 FPS","60 FPS","90 FPS","120 FPS"};int[] values={30,45,60,90,120};
        fps.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,speeds));
        int preferred=getSharedPreferences("runtime",MODE_PRIVATE).getInt("fps",60);
        for(int i=0;i<values.length;i++)if(values[i]==preferred)fps.setSelection(i);
        fps.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> a){}
            public void onItemSelected(AdapterView<?> a,View v,int pos,long id){getSharedPreferences("runtime",MODE_PRIVATE).edit().putInt("fps",values[pos]).apply();}
        });
        button("Start selected Android",()->{int sdk=SDKS[versions.getSelectedItemPosition()];
            if(!RomCatalog.available(this,sdk)){
                if(sdk==27){downloadOfficial();return;}
                showRomSources(sdk);return;}
            task("Preparing Android",()->RomCatalog.activate(this,sdk),()->{startActivity(new Intent(this,Render2Activity.class));finish();});
        });
        button("Download official Android 8.1",this::downloadOfficial);
        button("Official sources for selected Android",()->showRomSources(SDKS[versions.getSelectedItemPosition()]));
        button("Official new Twoyi (Android 13 / 17)",()->showModernTwoyi());
        button("Import compatible ROM (.7z)",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,IMPORT);});
        button("Diagnostics / settings",()->startActivity(new Intent(this,SettingsActivity.class)));
        button("Test host GPU",()->task("Testing graphics",()->Log.i("TwoyiGPU",GpuProbe.describe(this)),()->message(GpuProbe.last)));
        TextView hint=new TextView(this);hint.setText("Android 8.1: original ROM downloaded separately (about 210 MB). Other versions: experimental imports only. Profiles keep their own data. Shut down the guest before switching. FPS is a requested limit, not measured performance.");layout.addView(hint);
        if(state!=null)versions.setSelection(state.getInt("selection",0));
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(versions!=null)b.putInt("selection",versions.getSelectedItemPosition());}
    private void downloadOfficial(){
        if(RomCatalog.available(this,27)){message("Android 8.1 is already available.");return;}
        new AlertDialog.Builder(this).setTitle("Download Android 8.1").setMessage("Download about 210 MB over HTTPS, verify the original ROM checksum and store it locally. Wi-Fi recommended.")
          .setPositiveButton("Download",(d,w)->task("Downloading official Android 8.1",()->RomCatalog.downloadFactory(this,(bytes,total)->runOnUiThread(()->{
              if(!isFinishing()&&!isDestroyed())status.setText(total>0?"Downloading Android 8.1: "+(bytes*100/total)+"%":"Downloading: "+(bytes/1048576)+" MiB");
          })),()->message("Android 8.1 downloaded and verified. Select it and press Start."))).setNegativeButton("Cancel",null).show();
    }
    private void openOfficial(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(url)));}
        catch(android.content.ActivityNotFoundException e){message("Open this address in a browser: "+url);}
    }
    private void showModernTwoyi(){
        new AlertDialog.Builder(this).setTitle("Official Twoyi: Android 13 / 17")
          .setMessage("The current upstream app advertises Android 8.1, 13 and 17. This is a separate application and not a verified ROM for this legacy fork. Do not uninstall this app to install another without backing up your profiles. The upstream app may use the same package name or a different signature.")
          .setPositiveButton("Official APK download page",(d,w)->openOfficial("https://twoyi.app/android/"))
          .setNeutralButton("Official website",(d,w)->openOfficial("https://twoyi.app/"))
          .setNegativeButton("Cancel",null).show();
    }
    private void showRomSources(int sdk){
        if(sdk==27){
            new AlertDialog.Builder(this).setTitle("Official Android 8.1")
              .setMessage("Original Twoyi 0.5.4 ROM. Use the verified in-app download to obtain its rootfs, or view the official release.")
              .setPositiveButton("Download ROM",(d,w)->downloadOfficial())
              .setNeutralButton("Original release",(d,w)->openOfficial("https://github.com/twoyi/twoyi/releases/tag/0.5.4"))
              .setNegativeButton("Cancel",null).show();
            return;
        }
        if(sdk==33){showModernTwoyi();return;}
        new AlertDialog.Builder(this).setTitle("Android "+NAMES[versions.getSelectedItemPosition()]+" • official sources")
          .setMessage("No verified downloadable Twoyi ROM for this version was found. Google provides official Android source trees, but these are development resources, NOT bootable ROMs for this legacy engine. A dedicated ARM64 Twoyi port with matching guest services is required.")
          .setPositiveButton("AOSP versions / source tags",(d,w)->openOfficial("https://source.android.com/docs/setup/reference/build-numbers"))
          .setNeutralButton("Download source instructions",(d,w)->openOfficial("https://source.android.com/docs/setup/download"))
          .setNegativeButton("Cancel",null).show();
    }
    private void refresh(){int selected=versions.getSelectedItemPosition(),active=RomCatalog.activeSdk(this);String[] labels=new String[SDKS.length];
        for(int i=0;i<SDKS.length;i++)labels[i]="Android "+NAMES[i]+(SDKS[i]==active?" • active":RomCatalog.available(this,SDKS[i])?" • available":SDKS[i]==27?" • download":SDKS[i]==33?" • official new app / port required":" • port required");
        versions.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));
        if(selected>=0)versions.setSelection(selected);else for(int i=0;i<SDKS.length;i++)if(SDKS[i]==active)versions.setSelection(i);
        status.setText("Host Android "+Build.VERSION.RELEASE+" / API "+Build.VERSION.SDK_INT+" • "+Build.MODEL);
    }
    private void button(String text,Runnable run){Button b=new Button(this);b.setText(text);b.setOnClickListener(v->{if(!busy)run.run();});layout.addView(b);}
    private void message(String text){new AlertDialog.Builder(this).setMessage(text).setPositiveButton("OK",null).show();}
    private interface Job{void run()throws Exception;}
    private void task(String label,Job job,Runnable success){if(busy)return;busy=true;status.setText(label+"…");versions.setEnabled(false);
        new Thread(()->{Exception failure=null;try{job.run();}catch(Exception e){failure=e;Log.e("TwoyiROM",label,e);}
            final Exception error=failure;runOnUiThread(()->{if(isFinishing()||isDestroyed())return;busy=false;versions.setEnabled(true);refresh();if(error==null)success.run();else message(label+" failed: "+error.getMessage());});},"rom-manager").start();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(request!=IMPORT||result!=RESULT_OK||data==null||data.getData()==null)return;
        final android.net.Uri uri=data.getData();final int sdk=SDKS[versions.getSelectedItemPosition()];
        new AlertDialog.Builder(this).setTitle("Import Android "+NAMES[versions.getSelectedItemPosition()]).setMessage("Only use trusted Twoyi ports. Imported code runs with this app's permissions.").setPositiveButton("Import",(d,w)->task("Importing ROM",()->RomCatalog.importRom(this,uri,sdk),()->message("ROM imported; boot compatibility is not guaranteed."))).setNegativeButton("Cancel",null).show();
    }
}
