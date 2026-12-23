package com.sonkupik.k500;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.*;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;

@SuppressLint("MissingPermission")
public final class MainActivity extends Activity implements Session.Ui {
    final Handler handler=new Handler(Looper.getMainLooper());
    Session session;PanelView panel;BluetoothLeScanner scanner;boolean scanning;
    final LinkedHashMap<String,BluetoothDevice> devices=new LinkedHashMap<>();
    private String rememberedDevice="";
    private AlertDialog scanDialog;
    private final ArrayList<String> deviceKeys=new ArrayList<>();
    private final LinkedHashSet<String> preferredDevices=new LinkedHashSet<>();
    private final LinkedHashSet<String> profileDevices=new LinkedHashSet<>();
    private static final int PERMISSIONS=31,ENABLE_BT=32,IMPORT_PRESET=33,SAVE_PRESET=34;
    byte[] selected,saveSnapshot;String selectedName="",selectedFile="";String[] official;int localSlot;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        rememberedDevice=getPreferences(MODE_PRIVATE).getString("lastK500","");session=new Session(this,handler,this);
        try{official=PresetCatalog.ordered(getAssets().list("presets"));try(InputStream in=getAssets().open("presets/"+official[0])){select(Scene.read(in),official[0]);}panel=new PanelView(this,new Scene(this));FrameLayout frame=new FrameLayout(this);frame.setBackgroundColor(0xff101516);frame.addView(panel,new FrameLayout.LayoutParams(-1,-1));frame.setOnApplyWindowInsetsListener((v,insets)->{DisplayCutout c=insets.getDisplayCutout();v.setPadding(c==null?0:c.getSafeInsetLeft(),c==null?0:c.getSafeInsetTop(),c==null?0:c.getSafeInsetRight(),c==null?0:c.getSafeInsetBottom());return insets;});setContentView(frame);handler.post(this::restoreConnection);}
        catch(Exception e){TextView error=new TextView(this);error.setText("K500 cannot load design assets: "+e.getMessage());setContentView(error);}
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,()->{if(panel==null||!panel.back())finish();});
    }
    @Override public void onBackPressed(){if(panel!=null&&panel.back())return;super.onBackPressed();}
    // Insets controllers exist only once the decor is installed and attached.
    // Some OEM PhoneWindow implementations dereference a null DecorView during onCreate.
    void immersive(){
        View decor=getWindow().peekDecorView();
        if(decor==null||!decor.isAttachedToWindow())return;
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            WindowInsetsController c=decor.getWindowInsetsController();
            if(c!=null){c.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);c.hide(WindowInsets.Type.systemBars());}
        }else decor.setSystemUiVisibility(5894|1024|512);
    }
    @Override public void onAttachedToWindow(){super.onAttachedToWindow();immersive();}
    @Override public void onWindowFocusChanged(boolean has){super.onWindowFocusChanged(has);if(has)immersive();}
    @Override protected void onDestroy(){stopScan();if(session!=null)session.disconnect();super.onDestroy();}
    @Override public void changed(){if(panel!=null)panel.invalidate();if(session!=null&&session.connectedDevice()!=null){
        String id=session.connectedDevice().getAddress();
        if(!id.equals(rememberedDevice)){rememberedDevice=id;getPreferences(MODE_PRIVATE).edit().putString("lastK500",id).apply();}
    }}
    void disconnect(){stopScan();if(scanDialog!=null)scanDialog.dismiss();rememberedDevice="";getPreferences(MODE_PRIVATE).edit().remove("lastK500").apply();session.disconnect();}
    void restoreConnection(){
        String id=getPreferences(MODE_PRIVATE).getString("lastK500","");
        if(id.isEmpty()||Build.VERSION.SDK_INT>=31&&checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED)return;
        BluetoothAdapter adapter=adapter();try{if(adapter!=null&&adapter.isEnabled())session.connect(adapter.getRemoteDevice(id));}catch(RuntimeException ignored){}
    }
    void privacy(){
        final String detail;
        try(InputStream in=getAssets().open("privacy.txt")){detail=new String(Scene.read(in),java.nio.charset.StandardCharsets.UTF_8);}
        catch(IOException e){message("Privacy information unavailable");return;}
        new AlertDialog.Builder(this).setTitle("Privacy · SonKuPik K500").setMessage(detail).setPositiveButton("Close",null).setNeutralButton("Support",(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/masarray/k500/issues")));}catch(ActivityNotFoundException ignored){}}).show();
    }
    void message(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private BluetoothAdapter adapter(){BluetoothManager m=(BluetoothManager)getSystemService(BLUETOOTH_SERVICE);return m==null?null:m.getAdapter();}
    void find(){
        String[] perms=Build.VERSION.SDK_INT>=31?new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT}:new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
        for(String p:perms)if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED){requestPermissions(perms,PERMISSIONS);return;}
        BluetoothAdapter a=adapter();if(a==null){message("Bluetooth is unavailable");return;}
        if(!a.isEnabled()){startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),ENABLE_BT);return;}
        if(session.busy()&&!session.connected())session.disconnect();
        stopScan();scanner=a.getBluetoothLeScanner();if(scanner==null){message("Bluetooth LE unavailable");return;}
        if(scanDialog!=null)scanDialog.dismiss();
        devices.clear();deviceKeys.clear();preferredDevices.clear();profileDevices.clear();scanning=true;changed();
        try{scanner.startScan(null,new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scanCallback);}
        catch(RuntimeException e){stopScan();message("BLE scan failed");return;}
        handler.postDelayed(scanTimeout,8500);handler.postDelayed(quickScan,2200);
    }
    private void connectScanned(String key){
        BluetoothDevice selected=devices.get(key);stopScan();if(selected!=null)session.connect(selected);
    }
    private final Runnable quickScan=()->{
        if(scanning&&preferredDevices.size()==1)connectScanned(preferredDevices.iterator().next());
        else if(scanning&&preferredDevices.size()>1)showDevices();
    };
    private final Runnable scanTimeout=()->{
        if(!scanning)return;
        if(preferredDevices.size()==1){connectScanned(preferredDevices.iterator().next());return;}
        if(devices.isEmpty()){stopScan();message("No K500 found · turn it on and try again");return;}
        showDevices();
    };
    private void showDevices(){
        stopScan();
        if(isFinishing()||isDestroyed())return;
        ArrayList<String> keys=new ArrayList<>();
        if(!preferredDevices.isEmpty())keys.addAll(preferredDevices);
        else if(!profileDevices.isEmpty())keys.addAll(profileDevices);
        else keys.addAll(deviceKeys);
        String[] names=new String[keys.size()];
        for(int i=0;i<keys.size();i++){BluetoothDevice d=devices.get(keys.get(i));String name=null;try{name=d.getName();}catch(RuntimeException ignored){}
            names[i]=(name==null||name.trim().isEmpty()?"Bluetooth device":name)+" · "+keys.get(i).substring(Math.max(0,keys.get(i).length()-5));}
        scanDialog=new AlertDialog.Builder(this).setTitle("Select your K500").setItems(names,(d,i)->connectScanned(keys.get(i))).setNegativeButton("Cancel",null).create();
        scanDialog.show();
    }
    void stopScan(){
        handler.removeCallbacks(scanTimeout);handler.removeCallbacks(quickScan);
        if(scanning&&scanner!=null)try{scanner.stopScan(scanCallback);}catch(RuntimeException ignored){}
        boolean wasScanning=scanning;scanning=false;if(wasScanning)changed();
    }
    private final ScanCallback scanCallback=new ScanCallback(){
        @Override public void onScanResult(int type,ScanResult r){handler.post(()->{
            if(!scanning)return;BluetoothDevice d=r.getDevice();ScanRecord record=r.getScanRecord();
            String name=record==null?null:record.getDeviceName();if(name==null)try{name=d.getName();}catch(RuntimeException ignored){}
            String key=d.getAddress();boolean profile=record!=null&&record.getServiceUuids()!=null&&record.getServiceUuids().contains(new ParcelUuid(BleTransport.SERVICE));
            if(name==null||name.trim().isEmpty()){if(!profile)return;name="BLE device";}
            boolean preferred=Protocol.namedK500(name)&&(!name.toUpperCase(Locale.ROOT).contains("KTV_BT")||profile);
            if(!devices.containsKey(key)){if(devices.size()>=80)return;devices.put(key,d);deviceKeys.add(key);}
            if(preferred)preferredDevices.add(key);
            if(profile)profileDevices.add(key);
        });}
        @Override public void onScanFailed(int error){handler.post(()->{if(!scanning)return;stopScan();message("Scan failed "+error);});}
    };
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] r){super.onRequestPermissionsResult(code,p,r);if(code==PERMISSIONS){if(r.length==0)return;for(int x:r)if(x!=PackageManager.PERMISSION_GRANTED){message("Bluetooth permission required");return;}find();}}
    void chooseOfficialSource(boolean usb){
        ArrayList<String> rows=new ArrayList<>(),files=new ArrayList<>();
        for(String f:official)if(PresetCatalog.usb(f)==usb){rows.add(PresetCatalog.displayLabel(f));files.add(f);}
        if(rows.isEmpty()){message("No matching presets");return;}
        new AlertDialog.Builder(this).setTitle("Choose preset").setSingleChoiceItems(rows.toArray(new String[0]),files.indexOf(selectedFile),(d,i)->{selectOfficial(files.get(i));d.dismiss();}).show();
    }
    private final String[][] aliasCache=new String[2][4];
    private String outputAliasKey(byte[] memory,int zone){return "outputAlias."+(OutputProfile.pro(memory)?"pro4":"normal")+"."+zone;}
    String outputName(byte[] memory,int zone){int mode=OutputProfile.pro(memory)?1:0;String name=aliasCache[mode][zone];
        if(name==null)aliasCache[mode][zone]=name=getPreferences(MODE_PRIVATE).getString(outputAliasKey(memory,zone),OutputProfile.name(memory,zone));return name;}
    void renameOutput(byte[] memory,int zone){
        final String key=outputAliasKey(memory,zone);final int mode=OutputProfile.pro(memory)?1:0;
        EditText input=new EditText(this);input.setSingleLine(true);input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(12)});
        input.setText(outputName(memory,zone));input.selectAll();
        new AlertDialog.Builder(this).setTitle("Rename "+OutputProfile.PHYSICAL[zone]).setView(input)
            .setNegativeButton("Cancel",null).setNeutralButton("Reset",(d,w)->{getPreferences(MODE_PRIVATE).edit().remove(key).apply();aliasCache[mode][zone]=null;changed();})
            .setPositiveButton("Save",(d,w)->{String name=input.getText().toString().trim();if(!name.isEmpty()){getPreferences(MODE_PRIVATE).edit().putString(key,name).apply();aliasCache[mode][zone]=name;changed();}}).show();
    }
    boolean outputDlms(){return getPreferences(MODE_PRIVATE).getBoolean("outputDlms",false);}
    void outputDlms(boolean dlms){getPreferences(MODE_PRIVATE).edit().putBoolean("outputDlms",dlms).apply();}
    void selectProPreset(int index){
        if(index<0||index>=OutputProfile.PRESETS.length)return;
        String f=OutputProfile.PRESETS[index];
        try(InputStream in=getAssets().open("pro-presets/"+f)){
            select(Scene.read(in),f);
            if(f.equals(selectedFile)){selectedName="PRO4 "+f.substring(5,f.length()-5);changed();}
        }catch(IOException e){message("Cannot read PRO preset");}
    }
    void selectOfficial(String f){try(InputStream in=getAssets().open("presets/"+f)){select(Scene.read(in),f);}catch(IOException e){message("Cannot read preset");}}
    void select(byte[] b,String name){
        try{
            session.preview(b); // same validated native state decoder as every editor
            selected=b;selectedFile=name;selectedName=PresetCatalog.displayLabel(name);localSlot=0;changed();
        }catch(IllegalArgumentException e){message(e.getMessage());}
    }
    void previewSelected(){if(selected==null){message("Choose a preset first");return;}if(!session.hasPreview())session.preview(selected);panel.page(0);changed();}
    void recallSlot(int n){
        if(session.connected()){if(!session.recall(n))message("A slot operation is already in progress");return;}
        // While offline the numbered buttons preview the corresponding factory
        // catalog preset, never claim to know the physical slot contents.
        if(n>0&&n<=10&&n<=official.length){selectOfficial(official[n-1]);if(official[n-1].equals(selectedFile)&&session.hasPreview())localSlot=n;changed();}
    }
    void importFile(){Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("*/*");i.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,IMPORT_PRESET);}
    void saveFile(){
        try {saveSnapshot=session.exportPreview();}catch(IllegalArgumentException ex){message(ex.getMessage());return;}
        if(saveSnapshot==null)saveSnapshot=selected;
        if(saveSnapshot==null){message("Preview a preset first");return;}
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/octet-stream");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"SonKuPik-"+selectedFile.replace(".k500","").replace('_',' ')+".k500");startActivityForResult(i,SAVE_PRESET);}
    void sendFile(){
        if(selected==null||!session.connected()){message("Choose a preset and connect to K500 first");return;}
        final byte[] upload;
        try{byte[] edited=session.exportPreview();upload=edited!=null?edited:selected;}
        catch(IllegalArgumentException ex){message(ex.getMessage());return;}
        String[] slots=new String[10];for(int i=0;i<10;i++)slots[i]="Slot "+(i+1);
        new AlertDialog.Builder(this).setTitle("Send "+selectedName+" to K500").setItems(slots,(d,i)->new AlertDialog.Builder(this).setTitle("Replace slot "+(i+1)+"?").setMessage(OutputProfile.pro(State.preview(upload))?("UNVERIFIED PRO 4-WAY PROFILE. "+new CrossoverSafety().analyze(State.preview(upload)).message()+". Ideal electrical model only; driver phase, polarity, acoustics and K500 transfer are not qualified. Set manufacturer crossover limits, verify wiring and mute external amplifiers before sending. Replaces and recalls this slot."):"This writes the selected preset permanently, then recalls it and reads back the device.").setNegativeButton("Cancel",null).setPositiveButton("Send",(x,y)->{if(!session.upload(i+1,upload))message("Still applying live changes. Try again.");}).show()).show();
    }
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);
        if(req==ENABLE_BT&&result==RESULT_OK){find();return;}
        if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();
        if(req==IMPORT_PRESET)try(InputStream in=getContentResolver().openInputStream(uri)){if(in==null)return;ByteArrayOutputStream b=new ByteArrayOutputStream(1144);byte[] buf=new byte[1145];int n;while((n=in.read(buf))!=-1){if(b.size()+n>1144)throw new IOException("Invalid preset size");b.write(buf,0,n);}select(b.toByteArray(),"Imported preset");}catch(IOException e){message("Cannot import: "+e.getMessage());}
        if(req==SAVE_PRESET&&saveSnapshot!=null)try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out!=null){out.write(saveSnapshot);message("Preset saved");}}catch(IOException e){message("Cannot save preset");}
    }
    void valueDialog(String title,int value,int min,int max,Consumer<Integer> changed){
        LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);layout.setPadding(24,12,24,6);
        TextView text=new TextView(this);text.setTextSize(24);text.setText(String.valueOf(value));text.setGravity(Gravity.CENTER);layout.addView(text);
        SeekBar bar=new SeekBar(this);bar.setMax(max-min);bar.setProgress(Math.max(0,Math.min(max-min,value-min)));layout.addView(bar);
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar s,int n,boolean user){text.setText(String.valueOf(n+min));}public void onStartTrackingTouch(SeekBar s){}public void onStopTrackingTouch(SeekBar s){}});
        new AlertDialog.Builder(this).setTitle(title).setView(layout).setNegativeButton("Cancel",null).setPositiveButton("Apply",(d,i)->changed.accept(bar.getProgress()+min)).show();
    }
}
