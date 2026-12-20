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
    private AlertDialog scanDialog;private ArrayAdapter<String> scanRows;
    private final ArrayList<String> deviceKeys=new ArrayList<>();
    private static final int PERMISSIONS=31,ENABLE_BT=32,IMPORT_PRESET=33,SAVE_PRESET=34;
    byte[] selected,saveSnapshot;String selectedName="",selectedFile="";String[] official;int localSlot;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        immersive();rememberedDevice=getPreferences(MODE_PRIVATE).getString("lastK500","");session=new Session(this,handler,this);
        try{official=getAssets().list("presets");Arrays.sort(official);try(InputStream in=getAssets().open("presets/"+official[0])){select(Scene.read(in),official[0]);}panel=new PanelView(this,new Scene(this));setContentView(panel);handler.post(this::restoreConnection);}
        catch(Exception e){TextView error=new TextView(this);error.setText("K500 cannot load design assets: "+e.getMessage());setContentView(error);}
    }
    @Override public void onBackPressed(){if(panel!=null&&panel.back())return;super.onBackPressed();}
    void immersive(){getWindow().getDecorView().setSystemUiVisibility(5894|1024|512);}
    @Override public void onWindowFocusChanged(boolean has){super.onWindowFocusChanged(has);if(has)immersive();}
    @Override protected void onDestroy(){stopScan();if(session!=null)session.disconnect();super.onDestroy();}
    @Override public void changed(){if(panel!=null)panel.invalidate();if(session!=null&&session.connectedDevice()!=null){
        String id=session.connectedDevice().getAddress();
        if(!id.equals(rememberedDevice)){rememberedDevice=id;getPreferences(MODE_PRIVATE).edit().putString("lastK500",id).apply();}
    }}
    void disconnect(){rememberedDevice="";getPreferences(MODE_PRIVATE).edit().remove("lastK500").apply();session.disconnect();}
    void restoreConnection(){
        String id=getPreferences(MODE_PRIVATE).getString("lastK500","");
        if(id.isEmpty()||Build.VERSION.SDK_INT>=31&&checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)!=PackageManager.PERMISSION_GRANTED)return;
        BluetoothAdapter adapter=adapter();try{if(adapter!=null&&adapter.isEnabled())session.connect(adapter.getRemoteDevice(id));}catch(RuntimeException ignored){}
    }
    void message(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    @Override public void choose(List<BleTransport.Pair> pairs,Consumer<BleTransport.Pair> c){
        String[] rows=new String[pairs.size()];for(int i=0;i<rows.length;i++)rows[i]=pairs.get(i).toString();
        new AlertDialog.Builder(this).setTitle("Choose K500 BLE data channel").setItems(rows,(d,i)->c.accept(pairs.get(i))).setNegativeButton("Cancel",(d,i)->disconnect()).setOnCancelListener(d->disconnect()).show();
    }
    private BluetoothAdapter adapter(){BluetoothManager m=(BluetoothManager)getSystemService(BLUETOOTH_SERVICE);return m==null?null:m.getAdapter();}
    void find(){
        String[] perms=Build.VERSION.SDK_INT>=31?new String[]{Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT}:new String[]{Manifest.permission.ACCESS_FINE_LOCATION};
        for(String p:perms)if(checkSelfPermission(p)!=PackageManager.PERMISSION_GRANTED){requestPermissions(perms,PERMISSIONS);return;}
        BluetoothAdapter a=adapter();if(a==null){message("Bluetooth is unavailable");return;}
        if(!a.isEnabled()){startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE),ENABLE_BT);return;}
        stopScan();scanner=a.getBluetoothLeScanner();if(scanner==null){message("Bluetooth LE unavailable");return;}
        devices.clear();deviceKeys.clear();scanRows=new ArrayAdapter<>(this,android.R.layout.simple_list_item_1,new ArrayList<>());
        scanDialog=new AlertDialog.Builder(this).setTitle("Find K500 · Bluetooth LE").setAdapter(scanRows,(d,i)->{
            BluetoothDevice selectedDevice=devices.get(deviceKeys.get(i));stopScan();
            if(selectedDevice!=null)session.connect(selectedDevice);
        }).setNegativeButton("Cancel",(d,i)->stopScan()).setOnDismissListener(d->stopScan()).create();
        scanDialog.show();scanning=true;
        try{scanner.startScan(null,new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scanCallback);}
        catch(RuntimeException e){stopScan();message("BLE scan failed");return;}
        handler.postDelayed(scanTimeout,12000);
    }
    private final Runnable scanTimeout=()->{stopScan();if(scanDialog!=null&&scanDialog.isShowing())scanDialog.setTitle(devices.isEmpty()?"No named BLE devices found · try again":"Choose K500 BLE device");};
    void stopScan(){handler.removeCallbacks(scanTimeout);if(scanning&&scanner!=null)try{scanner.stopScan(scanCallback);}catch(RuntimeException ignored){}scanning=false;}
    private final ScanCallback scanCallback=new ScanCallback(){
        @Override public void onScanResult(int type,ScanResult r){handler.post(()->{
            if(!scanning)return;BluetoothDevice d=r.getDevice();String name=r.getScanRecord()==null?null:r.getScanRecord().getDeviceName();if(name==null)try{name=d.getName();}catch(RuntimeException ignored){}
            if(name==null||name.trim().isEmpty())return;String key=d.getAddress();
            if(devices.containsKey(key)||devices.size()>=80)return;
            devices.put(key,d);boolean preferred=name.toLowerCase(Locale.ROOT).contains("k500");
            int pos=preferred?0:deviceKeys.size();deviceKeys.add(pos,key);scanRows.insert(name+"  ·  "+key,pos);
        });}
        @Override public void onScanFailed(int error){handler.post(()->{stopScan();message("Scan failed "+error);});}
    };
    @Override public void onRequestPermissionsResult(int code,String[] p,int[] r){super.onRequestPermissionsResult(code,p,r);if(code==PERMISSIONS){for(int x:r)if(x!=PackageManager.PERMISSION_GRANTED){message("Bluetooth permission required");return;}find();}}
    void chooseOfficial(int first,int last){
        ArrayList<String> rows=new ArrayList<>(),files=new ArrayList<>();
        for(String f:official){try{int n=Integer.parseInt(f.substring(0,2));if(n>=first&&n<=last){rows.add(f.replace(".k500","").replace('_',' '));files.add(f);}}catch(Exception ignored){}}
        if(rows.isEmpty()){message("No matching presets");return;}
        new AlertDialog.Builder(this).setTitle("Choose preset").setSingleChoiceItems(rows.toArray(new String[0]),files.indexOf(selectedFile),(d,i)->{selectOfficial(files.get(i));d.dismiss();}).show();
    }
    void selectOfficial(String f){try(InputStream in=getAssets().open("presets/"+f)){select(Scene.read(in),f);}catch(IOException e){message("Cannot read preset");}}
    void select(byte[] b,String name){
        try{
            session.preview(b); // same validated native state decoder as every editor
            selected=b;selectedFile=name;selectedName=name.replace(".k500","").replace('_',' ');localSlot=0;changed();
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
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.setType("application/octet-stream");i.addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_TITLE,"SonKuPik-"+selectedName+".k500");startActivityForResult(i,SAVE_PRESET);}
    void sendFile(){
        if(selected==null||!session.connected()){message("Choose a preset and connect to K500 first");return;}
        final byte[] upload;
        try{byte[] edited=session.exportPreview();upload=edited!=null?edited:selected;}
        catch(IllegalArgumentException ex){message(ex.getMessage());return;}
        String[] slots=new String[10];for(int i=0;i<10;i++)slots[i]="Slot "+(i+1);
        new AlertDialog.Builder(this).setTitle("Send "+selectedName+" to K500").setItems(slots,(d,i)->new AlertDialog.Builder(this).setTitle("Replace slot "+(i+1)+"?").setMessage("This writes the selected preset permanently, then recalls it and reads back the device.").setNegativeButton("Cancel",null).setPositiveButton("Send",(x,y)->{if(!session.upload(i+1,upload))message("Still applying live changes. Try again.");}).show()).show();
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
