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
    private LinearLayout layout,actions; private TextView status; private Spinner versions; private boolean busy; private TwoyiUi design;
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        if(Render2Activity.hasLaunched || TwoyiStatusManager.getInstance().isStarted()){startActivity(new Intent(this,Render2Activity.class));finish();return;}
        design=new TwoyiUi(this);design.chrome();
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(TwoyiUi.BG);
        layout=design.column();design.pad(layout,20);scroll.addView(layout);setContentView(scroll);
        layout.addView(design.text("ESPACE DE VIRTUALISATION",11,TwoyiUi.ACCENT,true));design.gap(layout,8);
        layout.addView(design.text("Twoyi",34,TwoyiUi.TEXT,true));
        status=design.text("",13,TwoyiUi.MUTED,false);layout.addView(status);design.gap(layout,22);
        LinearLayout cards=design.card(layout);cards.addView(design.text("Mes systèmes",20,TwoyiUi.TEXT,true));design.gap(cards,8);
        addSystem(cards,27,"Android 8.1","Twoyi • 202 Mo",()->selectAndStart(27));
        addSystem(cards,33,"Android 13","LineageOS 20 • 1,16 Go",()->selectAndStart(33));
        LinearLayout config=design.card(layout);config.addView(design.text("Gestion des ROM",18,TwoyiUi.TEXT,true));design.gap(config,8);
        versions=new Spinner(this);versions.setBackground(design.shape(TwoyiUi.BG,12,TwoyiUi.BORDER));design.pad(versions,12);config.addView(versions,new LinearLayout.LayoutParams(-1,design.dp(54)));refresh();
        design.gap(config,12);config.addView(design.text("Limite de fréquence de rendu",13,TwoyiUi.MUTED,false));
        Spinner fps=new Spinner(this);fps.setBackground(design.shape(TwoyiUi.BG,12,TwoyiUi.BORDER));design.pad(fps,12);config.addView(fps,new LinearLayout.LayoutParams(-1,design.dp(54)));String[] speeds={"30 FPS","45 FPS","60 FPS","90 FPS","120 FPS"};int[] values={30,45,60,90,120};
        fps.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,speeds));
        int preferred=getSharedPreferences("runtime",MODE_PRIVATE).getInt("fps",60);
        for(int i=0;i<values.length;i++)if(values[i]==preferred)fps.setSelection(i);
        fps.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(AdapterView<?> a){}
            public void onItemSelected(AdapterView<?> a,View v,int pos,long id){getSharedPreferences("runtime",MODE_PRIVATE).edit().putInt("fps",values[pos]).apply();}
        });
        design.gap(config,12);actions=config;
        button("Démarrer le système sélectionné",()->{int sdk=SDKS[versions.getSelectedItemPosition()];
            if(sdk==33){startActivity(new Intent(this,ModernAndroidActivity.class).putExtra("autoStart",true));return;}
            if(!RomCatalog.available(this,sdk)){
                if(sdk==27){downloadOfficial();return;}
                downloadSelected(sdk);return;}
            task("Preparing Android",()->RomCatalog.activate(this,sdk),()->{startActivity(new Intent(this,Render2Activity.class));finish();});
        });
        button("Télécharger la ROM sélectionnée",()->downloadSelected(SDKS[versions.getSelectedItemPosition()]));
        button("Importer une ROM (.7z)",()->{if(SDKS[versions.getSelectedItemPosition()]==33){message("Android 13 uses its own .vrom engine. Use Download selected Android ROM.");return;} Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,IMPORT);});
        actions=design.card(layout);actions.addView(design.text("Outils et paramètres",18,TwoyiUi.TEXT,true));design.gap(actions,8);
        button("Diagnostics / paramètres",()->startActivity(new Intent(this,SettingsActivity.class)));
        button("Tester le GPU hôte",()->task("Testing graphics",()->Log.i("TwoyiGPU",GpuProbe.describe(this)),()->message(GpuProbe.last)));
        layout.addView(design.text("Les ROM 8.1 et 13 sont téléchargeables directement. Les autres versions nécessitent un portage compatible. 28 connexions maximum.",12,TwoyiUi.MUTED,false));
        if(state!=null)versions.setSelection(state.getInt("selection",0));
    }
    @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(versions!=null)b.putInt("selection",versions.getSelectedItemPosition());}
    private void downloadOfficial(){
        if(RomCatalog.available(this,27)){message("Android 8.1 is already available.");return;}
        new AlertDialog.Builder(this).setTitle("Download Android 8.1").setMessage("Download the original rootfs.7z over HTTPS with up to 28 parallel connections, verify its SHA-256 and store it locally. No APK is downloaded. Wi-Fi recommended.")
          .setPositiveButton("Download",(d,w)->task("Downloading official Android 8.1",()->RomCatalog.downloadFactory(this,(bytes,total)->runOnUiThread(()->{
              if(!isFinishing()&&!isDestroyed())status.setText(total>0?"Downloading Android 8.1 (up to 28 connections): "+(bytes*100/total)+"%":"Downloading: "+(bytes/1048576)+" MiB");
          })),()->message("Android 8.1 downloaded and verified. Select it and press Start."))).setNegativeButton("Cancel",null).show();
    }
    private void downloadSelected(int sdk){
        if(sdk==27){downloadOfficial();return;}
        if(sdk==33){startActivity(new Intent(this,ModernAndroidActivity.class));return;}
        if(RomCatalog.available(this,sdk)){message("This Android ROM is already available.");return;}
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(20*getResources().getDisplayMetrics().density);form.setPadding(pad,0,pad,0);
        EditText url=new EditText(this);url.setHint("https://.../rootfs.7z");url.setSingleLine(true);url.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);form.addView(url);
        EditText sha=new EditText(this);sha.setHint("SHA-256 (64 hex characters)");sha.setSingleLine(true);form.addView(sha);
        final String version=NAMES[versions.getSelectedItemPosition()];
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Download Android "+version+" ROM")
          .setMessage("No official compatible download is known for this legacy engine. Enter a trusted direct HTTPS link to a Twoyi ARM64 rootfs .7z and its published SHA-256. Stock Android images and APKs are not supported. The ROM will be downloaded inside this app with up to 28 parallel connections.")
          .setView(form).setPositiveButton("Download",null).setNegativeButton("Cancel",null).create();
        dialog.setOnShowListener(x->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String link=url.getText().toString().trim(),digest=sha.getText().toString().trim().toLowerCase(java.util.Locale.US);
            if(!link.startsWith("https://")){url.setError("Direct HTTPS ROM URL required");return;}
            if(!digest.matches("[0-9a-f]{64}")){sha.setError("Valid SHA-256 required");return;}
            dialog.dismiss();
            task("Downloading Android "+version,()->RomCatalog.downloadRom(this,sdk,link,digest,(bytes,total)->runOnUiThread(()->{
                if(!isFinishing()&&!isDestroyed())status.setText(total>0?"Downloading Android "+version+" (up to 28 connections): "+(bytes*100/total)+"%":"Downloading: "+(bytes/1048576)+" MiB");
            })),()->message("ROM downloaded and verified. Boot compatibility is not guaranteed. Press Start to install."));
        }));
        dialog.show();
    }
    private void refresh(){int selected=versions.getSelectedItemPosition(),active=RomCatalog.activeSdk(this);String[] labels=new String[SDKS.length];
        for(int i=0;i<SDKS.length;i++)labels[i]="Android "+NAMES[i]+(SDKS[i]==33?(ModernAndroidActivity.hasRom(this)?" • Wayondroid ROM ready":" • Wayondroid ROM download"):SDKS[i]==active?" • active":RomCatalog.available(this,SDKS[i])?" • available":SDKS[i]==27?" • download":" • compatible ROM required");
        versions.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));
        if(selected>=0)versions.setSelection(selected);else for(int i=0;i<SDKS.length;i++)if(SDKS[i]==active)versions.setSelection(i);
        status.setText("Host Android "+Build.VERSION.RELEASE+" / API "+Build.VERSION.SDK_INT+" • "+Build.MODEL);
    }
    private void button(String text,Runnable run){design.add(actions,design.button(text,text.startsWith("Démarrer"),()->{if(!busy)run.run();}));}
    private void addSystem(LinearLayout parent,int sdk,String name,String details,Runnable run){
        LinearLayout item=design.row();design.pad(item,10);item.setBackground(design.shape(TwoyiUi.BG,14,TwoyiUi.BORDER));
        TextView icon=design.text(sdk==27?"8.1":"13",21,TwoyiUi.ACCENT,true);icon.setGravity(android.view.Gravity.CENTER);icon.setBackground(design.shape(TwoyiUi.CARD,12,0));item.addView(icon,new LinearLayout.LayoutParams(design.dp(54),design.dp(54)));
        LinearLayout info=design.column();info.setPadding(design.dp(12),0,design.dp(4),0);item.addView(info,new LinearLayout.LayoutParams(0,-2,1));info.addView(design.text(name,17,TwoyiUi.TEXT,true));info.addView(design.text(details,12,TwoyiUi.MUTED,false));
        Button open=design.button("Ouvrir",true,()->{if(!busy)run.run();});item.addView(open,new LinearLayout.LayoutParams(design.dp(84),design.dp(48)));design.add(parent,item);
    }
    private void selectAndStart(int sdk){
        if(sdk==33){startActivity(new Intent(this,ModernAndroidActivity.class));return;}
        versions.setSelection(0);
        if(!RomCatalog.available(this,sdk)){downloadOfficial();return;}
        task("Préparation Android 8.1",()->RomCatalog.activate(this,sdk),()->{startActivity(new Intent(this,Render2Activity.class));finish();});
    }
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
