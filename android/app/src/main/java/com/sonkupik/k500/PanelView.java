package com.sonkupik.k500;

import android.graphics.*;
import android.view.*;
import java.util.*;
import java.util.function.Function;
import static com.sonkupik.k500.Protocol.*;

/** Stable native design-space nodes; pointer capture does not depend on model rebuild. */
final class PanelView extends View implements Scene.Overlay {
    final MainActivity a;final Scene scene;Scene.Node root;
    GraphicEditor editor;boolean swallowEditorRelease;int eqBack=0;
    int screen=0,zone=0,mic=0,eqSection=2,band=1,focus=0,presetBank=0;
    Viewport viewport=new Viewport(932,430);byte[] m;
    final Map<String,String> texts=new HashMap<>();final Map<String,Float> dys=new HashMap<>(),dxs=new HashMap<>(),widths=new HashMap<>();
    final Set<String> hidden=new HashSet<>();
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final int[] colors={0xffffb85b,0xffff6596,0xfff4d959,0xff9be575,0xff42e7ba,0xff3cdaff,0xffad7dff,0xfffa9467,0xffd8f991,0xfff0a9fd};
    final String[] mixValues={"197:6148","197:6181","197:6214","197:6244","197:6275","197:6306","197:6337"};
    final String[] mixCaps={"197:6174","197:6207","197:6237","197:6268","197:6299","197:6330","197:6361"};
    int drag=-1,gestureGeneration=-1;float downX,downY;int primary=-1,secondary=-1;
    final byte[][] compare=new byte[9][];boolean lastOnline;int lastEditorGeneration=-1;
    boolean multiTouch=false,linkPreview=false,dlmsMode,xoMenu=false;
    private final PrecisionTouch touchX=new PrecisionTouch(),touchY=new PrecisionTouch(),touchQ=new PrecisionTouch();
    private final ResponsePaint responsePaint=new ResponsePaint();
    private final OutputProfile.Curves outputCurves=new OutputProfile.Curves();
    private final CrossoverSafety crossoverSafety=new CrossoverSafety();
    private String sectionName(int section){return section>=3&&section<=6?a.outputName(m,section-3):State.EQ_NAMES[section];}
    private final float[][] eqCurves=new float[12][181];
    private final int[][] curveKeys=new int[12][4];
    private static final float XL=310,XR=893,XT=165,XB=307;
    PanelView(MainActivity activity,Scene s){super(activity);a=activity;scene=s;dlmsMode=a.outputDlms();root=scene.pages.get(Scene.IDS[0]);setFocusable(true);setContentDescription("K500 control console");}
    boolean back(){if(xoMenu){xoMenu=false;invalidate();return true;}if(editor!=null){editor=null;invalidate();return true;}if(screen==1&&eqBack!=1){page(eqBack);return true;}if(screen==8){page(5);return true;}if(screen!=0){page(0);return true;}return false;}
    void page(int n){xoMenu=false;editor=null;screen=n;root=scene.pages.get(Scene.IDS[n]);drag=-1;if(n==1){band=Math.min(band,State.EQ_COUNTS[eqSection]-1);}invalidate();}
    private boolean online(){return a.session.live();}
    private void need(){a.message(online()?"Control not available for this K500 state":"Connect to K500 to control hardware");}
    private void put(String id,String text){texts.put(id,text);}
    private String db(double v){return String.format(Locale.US,"%.1f dB",v);}
    private String hz(int v){return v<1000?v+" Hz":String.format(Locale.US,"%.2f kHz",v/1000.0).replaceAll("0+ kHz$"," kHz").replace(". kHz"," kHz");}
    private int read(int o){return m==null?0:u(m[o]);}
    private int file(int f){return m==null?0:State.file(m,f);}
    private int f16(int f){return m==null?0:State.file16(m,f);}
    private void shift(String id,float dy){dys.put(id,dy);}
    private void slider(String value,String fill,String thumb,float ratio,float maxWidth,String t){
        ratio=Math.max(0,Math.min(1,ratio));put(value,t);Scene.Node n=root.byId(fill),h=root.byId(thumb);
        if(n!=null&&h!=null){float w=maxWidth*ratio;widths.put(fill,w);dxs.put(thumb,n.ax()+w-h.w/2-h.ax());}
    }
    private boolean toneEditable(int row){return row==0||!online()||row==1&&read(0x8c)==1;}
    private String toneValue(int row,int raw){
        if(!State.toneValid(row,raw))return "—";
        if(row==0)return raw==0?"OFF":(raw-91)+" dB";
        if(row==3)return hz(raw);
        return db((raw-120)/10.0);
    }
    private int toneHit(float x,float y){
        if(x<552||x>918||y<151||y>377)return -1;
        return clamp((int)((y-151)/45),0,4);
    }
    private void bindings(){
        texts.clear();dys.clear();dxs.clear();widths.clear();hidden.clear();
        boolean now=online();int generation=a.session.editorGeneration();if(now!=lastOnline||generation!=lastEditorGeneration){linkPreview=false;xoMenu=false;Arrays.fill(compare,null);lastOnline=now;lastEditorGeneration=generation;if(gestureGeneration!=generation){drag=-1;primary=secondary=-1;if(editor!=null)editor.cancel();}}
        m=a.session.state();
        if(screen==0&&m!=null){for(int z=0;z<4;z++)put("197:"+(6271+31*z),a.outputName(m,z));for(int i=0;i<4;i++){String scaleId="197:"+(6261+i*31);put(scaleId,"+12");widths.put(scaleId,22f);}for(int i=0;i<7;i++){
            double v=State.volume(m,i);put(mixValues[i],i<3?Integer.toString((int)v):db(v));Scene.Node cap=root.byId(mixCaps[i]);
            if(cap!=null){float center=GraphMath.faderY(i,v);shift(mixCaps[i],center-cap.h/2-cap.ay());}
        }}
        if(screen==1&&m!=null){
            put("197:6397","‹  "+State.EQ_COUNTS[eqSection]+"-BAND EQUALIZER · "+sectionName(eqSection));
            put("197:6398",State.eqBypassed(m,eqSection)?"EQ BYPASSED":online()?"K500 RESPONSE":"PRESET RESPONSE");
            hidden.add("197:6495"); // Replace the static Figma key with state-bound hardware key.
            int t=State.type(m,eqSection,band);put("197:6482","BAND "+(band+1)+" · "+(t==16?"LOW SHELF":t==32?"HIGH SHELF":"BELL"));
            put("197:6485",hz(State.hz(m,eqSection,band)));put("197:6488",db(State.gain(m,eqSection,band)/10.0));put("197:6491",String.format(Locale.US,"%.2f",State.q(m,eqSection,band)/10.0));
            for(int j=0;j<7;j++){
                hidden.add("197:"+(6499+j*4));
            }
            // Native plot owns every grid/axis/curve/handle; no Figma fixture labels.
            hidden.add("197:6399");
            for(int id=6400;id<=6480;id++)hidden.add("197:"+id);
        }
        if(screen==2&&m!=null){
            hidden.addAll(Arrays.asList("198:6185","198:6198","198:6211","198:6224","198:6151","198:6154"));
            put("198:6150",Integer.toString(read(1)));put("198:6175",mic==0?"MIC A SETTINGS":"MIC B SETTINGS");
            slider("198:6164","198:6166","198:6167",read(0xb)/84f,224,""+read(0xb));
            slider("198:6169","198:6171","198:6172",read(0xa)/84f,224,""+read(0xa));
        }
        if(screen==3&&m!=null){
            slider("198:6311","198:6313","198:6314",file(0x74)/100f,204,""+file(0x74));
            slider("198:6316","198:6318","198:6319",file(0x76)/100f,204,""+file(0x76));
            slider("198:6321","198:6323","198:6324",(f16(0xc8)-500)/4500f,204,f16(0xc8)+" ms");
            slider("198:6326","198:6328","198:6329",f16(0xca)/100f,204,f16(0xca)+" ms");
            slider("198:6340","198:6342","198:6343",file(0x7b)/100f,204,""+file(0x7b));
            slider("198:6345","198:6347","198:6348",file(0x7c)/10f,204,""+file(0x7c));
            slider("198:6350","198:6352","198:6353",f16(0xcc)/1000f,204,f16(0xcc)+" ms");
            slider("198:6355","198:6357","198:6358",file(0x81)/100f,204,(file(0x81)-50)+"%");
            put("198:6332",hz(f16(0xc0)));put("198:6335",hz(f16(0xc2)));put("198:6361",hz(f16(0xc4)));put("198:6364",hz(f16(0xc6)));
        }
        if(screen==4&&m!=null){
            hidden.add("198:6429"); // Native output workspace owns all right-panel content and hitboxes.
        }
        if(screen==5||screen==8){
            if(screen==8){
                put("200:6191",PresetCatalog.TITLES[presetBank]+" · 10 PRESETS");
                for(int i=0;i<PresetCatalog.BANK_SIZE;i++){
                    String f=a.official[presetBank*PresetCatalog.BANK_SIZE+i];int id=6248+5*i;
                    put("200:"+(id+2),PresetCatalog.labelNumber(f));
                    put("200:"+(id+3),PresetCatalog.name(f));
                    put("200:"+(id+4),PresetCatalog.usb(f)?"USB":"BT");
                }
            }
            if(a.session.hasPreview()&&a.selected!=null&&m!=null){
                put(screen==5?"198:6603":"200:6238",a.selectedName+"  |  MUSIC "+(int)State.volume(m,0)+"  ·  MIC "+(int)State.volume(m,1)+"  ·  FX "+(int)State.volume(m,2)+"  ·  MAIN "+db(State.volume(m,3)));
            }else if(online())put(screen==5?"198:6603":"200:6238","Live K500 settings · choose a preset to preview");
            put(screen==5?"198:6606":"200:6241","OPEN MIX");
            if(a.session.connected()){
                put(screen==5?"198:6513":"200:6148","10 hardware slots");
                put(screen==5?"198:6554":"200:6189","Tap a slot to recall");
            }else {put(screen==5?"198:6513":"200:6148","10 local factory previews");put(screen==5?"198:6554":"200:6189","Tap to preview locally");}
        }
        if(screen==6){
            put("198:6648",a.scanning?"SEARCHING":a.session.connected()?"CONNECTED":a.session.busy()?"CONNECTING":"OFFLINE");
            put("198:6651",a.scanning?"SEARCHING":"FIND K500");put("198:6654",a.scanning||a.session.busy()?"CANCEL":"DISCONNECT");
            put("198:6656",a.scanning?"Finding nearby K500":a.session.status());
            put("198:6657","Automatic sync");put("198:6658","Device settings load after connection");
            if(m!=null){
                put("198:6681",online()?"Device settings":"Local settings");
                put("198:6665",""+read(3));put("198:6668",read(0x8c)==1?"VR OFF":"VR ON");
                put("198:6677",""+(read(0x8e)+1));put("198:6680",""+(read(0x8d)+1));
            }
        }
        if(screen==7&&m!=null){
            for(int i=0;i<6;i++){
                int v=read(0x16+Math.min(i,4))-12;put("198:"+(6719+8*i),v+" dB");Scene.Node cap=root.byId("198:"+(6722+8*i));
                if(cap!=null)shift(cap.id,195+118*(1-(v+12)/24f)-cap.h/2-cap.ay());
            }
            put("198:6772",""+(read(9)-7));
            for(int row=0;row<5;row++){
                int id=6777+row*5,raw=State.toneRaw(m,row);
                slider("198:"+id,"198:"+(id+2),"198:"+(id+3),State.tonePosition(row,raw),350,toneValue(row,raw));
                if(online()&&row>0&&read(0x8c)!=1)put("198:"+id,"VR ON");
            }
        }
    }
    @Override public String text(Scene.Node n){
        if(n.t.equals("PREVIEW MODE"))return online()?"LIVE":a.scanning?"SEARCHING":a.session.busy()?"CONNECTING":"PREVIEW MODE";
        if(n.t.equals("K500 NOT CONNECTED"))return online()?"K500 · BLUETOOTH LE":a.scanning?"FINDING K500":a.session.busy()?"READING DEVICE":a.session.connected()?"TAP HERE TO SYNC":"LOCAL EDITOR";
        return texts.getOrDefault(n.id,n.t);
    }
    @Override public float opacity(Scene.Node n){
        if(n.id.equals("198:6652"))return a.scanning||a.session.connected()||a.session.busy()?1:n.alpha;
        if(screen==7&&online()&&m!=null){
            // De-emphasize non-interactive track/thumb; keep labels readable.
            switch(n.id){
                case "198:6784": case "198:6785":
                    if(toneEditable(1))break;
                    return .35f*n.alpha;
                case "198:6789": case "198:6790":
                case "198:6794": case "198:6795":
                case "198:6799": case "198:6800":
                    return .35f*n.alpha;
                default: break;
            }
        }
        return n.alpha;
    }
    @Override public int foreground(Scene.Node n){
        if(screen==1&&(n.id.equals("197:6482")||n.id.equals("197:6485")||n.id.equals("197:6488")||n.id.equals("197:6491")))return colors[band];
        return n.fg;
    }
    private boolean presetRow(Scene.Node n){return screen==8&&n.name.endsWith(".k500");}
    private boolean activePreset(Scene.Node n){
        if(!a.session.hasPreview()||!presetRow(n))return false;
        int i=(Integer.parseInt(n.id.substring(4))-6248)/5;
        return a.official[presetBank*PresetCatalog.BANK_SIZE+i].equals(a.selectedFile);
    }
    @Override public int background(Scene.Node n){
        if(presetRow(n))return activePreset(n)?0xff1f3837:0xff10191d;
        if(n.name.equals("Identity")&&n.parent!=null&&presetRow(n.parent))return activePreset(n.parent)?0xff65d6d1:0xff304347;
        return n.bg;
    }
    @Override public int border(Scene.Node n){return presetRow(n)?activePreset(n)?0xff4de9d7:0xff354448:n.border;}
    @Override public boolean glow(Scene.Node n){return !presetRow(n);}
    @Override public boolean hide(Scene.Node n){return hidden.contains(n.id);}
    @Override public float dy(Scene.Node n){return dys.getOrDefault(n.id,0f);}
    @Override public float dx(Scene.Node n){return dxs.getOrDefault(n.id,0f);}
    @Override public float width(Scene.Node n){return widths.getOrDefault(n.id,n.w);}
    @Override protected void onDraw(Canvas canvas){
        super.onDraw(canvas);bindings();canvas.drawColor(0xff101516);
        viewport=new Viewport(getWidth(),getHeight());
        // Draw the original full-width background once, then the two fixed
        // rails and flexible mixer body. Direct child bounds never cross rails.
        scene.renderBackground(canvas,root,this,viewport);
        drawZone(canvas,0,Viewport.TOP,viewport.rail);
        drawZone(canvas,Viewport.BOTTOM,Viewport.H,viewport.footer);
        int save=canvas.save();canvas.translate(0,viewport.headEnd);canvas.scale(viewport.sx,viewport.body);canvas.translate(0,-Viewport.TOP);
        if(editor!=null){editor.draw(canvas,viewport);canvas.restoreToCount(save);return;}
        scene.renderZone(canvas,root,this,Viewport.TOP,Viewport.BOTTOM,viewport.unit/viewport.sx,viewport.unit/viewport.body);
        if(screen==1&&m!=null){drawEq(canvas);drawEqInspector(canvas);boolean bypass=State.eqBypassed(m,eqSection);drawHardwareKey(canvas,823,257,92,44,bypass?"BYPASSED":"BYPASS",bypass,0xffee934c);}
        if(m!=null&&screen==7){
            for(int i=0;i<6;i++)drawHardwareKey(canvas,20+i*85,105,72,36,new String[]{"INPUT 1","INPUT 2","BT","USB DRIVE","OPTICAL","USB AUDIO"}[i],read(6)==i,0xff4ba7ff);
            if(online())drawText(canvas,read(0x8c)==1?"MID / TREBLE · PRESET ONLY · TAP FOR EQ":"VR ON · SYSTEM TO ENABLE SOFTWARE BASS",734,387,8,0xff9ab2bb);
        }
        if(m!=null&&screen==2){drawMicPreviews(canvas);drawHardwareKey(canvas,19,167,110,46,"MIC A",mic==0,0xff48e79e);drawHardwareKey(canvas,134,167,110,46,"MIC B",mic==1,0xff48e79e);}
        if(m!=null&&screen==4)drawOutput(canvas);
        if((screen==5||screen==8)&&(a.session.connected()?a.session.slot():a.session.hasPreview()?a.localSlot:0)>0){int i=(a.session.connected()?a.session.slot():a.localSlot)-1;float x=18+(i%2)*140,y=109+(i/2)*51;p.setColor(0xff4ed5c7);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);canvas.drawRoundRect(x+1,y+1,x+136,y+46,4,4,p);p.setStyle(Paint.Style.FILL);}
        if(screen==3&&m!=null)drawFx(canvas);
        if(screen==6)drawText(canvas,"PRIVACY & APP INFO",222,379,10,0xffa5b6bc);
        canvas.restoreToCount(save);
    }
    private void drawZone(Canvas canvas,float from,float to,float sy){
        int save=canvas.save();canvas.translate(0,viewport.y(from));canvas.scale(viewport.sx,sy);canvas.translate(0,-from);
        Scene.Node source=root;
        if(from==0&&screen==1)source=scene.pages.get(Scene.IDS[eqSection<2?2:eqSection==2?1:eqSection<7?4:3]);
        scene.renderZone(canvas,source,this,from,to,viewport.unit/viewport.sx,from>=Viewport.BOTTOM?1:viewport.unit/sy);canvas.restoreToCount(save);
    }
    private void drawMicPreviews(Canvas c){
        final float[] left={289,605,289,605},top={148,148,279,279};
        for(int kind=0;kind<4;kind++){
            float l=left[kind],t=top[kind],r=l+201,b=t+56;
            p.setStyle(Paint.Style.FILL);p.setColor(0xff0a1317);c.drawRect(l,t,r,b,p);
            for(int j=1;j<=3;j++){p.setColor(0xff26373d);p.setStrokeWidth(.75f);c.drawLine(l,t+14*j,r,t+14*j,p);}
            if(kind==3){int level=read(0x1b);for(int j=0;j<4;j++){float x=l+7+j*48;p.setColor(j<level?0xfff6a879:0xff2c3d43);c.drawRoundRect(x,t+16,x+41,b-16,3,3,p);}drawText(c,"LEVEL "+level,r-30,b-5,9,0xffd5b6a2);continue;}
            Path path=new Path();double[][] eq=null;
            if(kind==0){int count=State.EQ_COUNTS[mic];eq=new double[count][];for(int j=0;j<count;j++)eq[j]=biquad(State.hz(m,mic,j),State.q(m,mic,j)/10.0,State.gain(m,mic,j)/10.0,State.type(m,mic,j));}
            for(int j=0;j<=100;j++){float n=j/100f,x=l+n*201,y;
                if(kind==1){double in=-60+n*60;double out=GraphMath.compressor(in,read(0xf)-50,Math.max(1,read(0x10)));y=b-(float)((out+60)/60)*56;}
                else if(kind==2){double f=fromLog(n);double d=GraphMath.crossover(read(xoType(mic,true)),true,f16(xoField(mic,true)),f)+GraphMath.crossover(read(xoType(mic,false)),false,f16(xoField(mic,false)),f);y=t+GraphMath.clamp((float)-d/48,0,1)*56;}
                else{double d=0;for(double[] co:eq)d+=response(co,fromLog(n));y=t+28-GraphMath.clamp((float)d,-24,24)/24*28;}
                if(j==0)path.moveTo(x,y);else path.lineTo(x,y);
            }
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setColor(kind==0?0xff67e8ad:kind==1?0xff73d9ec:0xffefcc70);c.drawPath(path,p);p.setStyle(Paint.Style.FILL);
        }
    }
    private void drawEqInspector(Canvas c){
        float[] fraction={logNorm(State.hz(m,eqSection,band)),(State.gain(m,eqSection,band)+240)/480f,(float)(Math.log(Math.max(1,State.q(m,eqSection,band)))/Math.log(250))};
        for(int i=0;i<3;i++){float y=132+i*56,x=742+166*fraction[i];p.setStyle(Paint.Style.FILL);p.setColor(0xff081216);c.drawRoundRect(742,y-2,908,y+2,2,2,p);p.setColor(colors[band]);c.drawRoundRect(742,y-2,x,y+2,2,2,p);int save=c.save();c.scale(viewport.unit/viewport.sx,viewport.unit/viewport.body,x,y);c.drawCircle(x,y,5,p);c.restoreToCount(save);}
    }
    private void drawHardwareKey(Canvas c,float x,float y,float width,float height,String text,boolean active,int color){
        Bitmap skin=scene.image(active?"ff2d7092e6a5a68a.png":"731dba4a075d2e68.png");if(skin==null)return;
        int saved=c.save();c.scale(viewport.unit/viewport.sx,viewport.unit/viewport.body,x+width/2,y+height/2);
        float w=Math.min(width-2,(height-2)*72/37f),hh=w*37/72f,left=x+(width-w)/2,top=y+(height-hh)/2;
        p.setColor(Color.WHITE);p.setStyle(Paint.Style.FILL);c.drawBitmap(skin,null,new RectF(left,top,left+w,top+hh),p);
        if(active){p.setColor(color);if(android.os.Build.VERSION.SDK_INT>=29)p.setBlendMode(BlendMode.COLOR);c.drawRoundRect(left+w*.035f,top+hh*.045f,left+w*.965f,top+hh*.865f,4,4,p);if(android.os.Build.VERSION.SDK_INT>=29)p.setBlendMode(BlendMode.SRC_OVER);}
        p.setTypeface(scene.editorTypeface());p.setTextSize(11);p.setTextAlign(Paint.Align.CENTER);p.setColor(active?Color.WHITE:0xff101b20);c.drawText(text,x+width/2,y+height/2-(p.ascent()+p.descent())/2,p);c.restoreToCount(saved);
    }
    private void drawFx(Canvas c){
        p.setColor(0xff0c1114);p.setStyle(Paint.Style.FILL);c.drawRect(47,117,439,215,p);c.drawRect(509,117,901,215,p);
        p.setStrokeWidth(1);p.setColor(0xff26353a);for(int i=0;i<8;i++){c.drawLine(47+i*56,117,47+i*56,215,p);c.drawLine(509+i*56,117,509+i*56,215,p);}for(int i=0;i<5;i++){c.drawLine(47,117+i*24,439,117+i*24,p);c.drawLine(509,117+i*24,901,117+i*24,p);}
        Path path=new Path();float gain=file(0x74)/100f,pre=f16(0xca),decay=Math.max(1,f16(0xc8));for(int i=0;i<=100;i++){float ms=i*15f;float amp=ms<pre?0:(float)(gain*Math.exp(-6.9*(ms-pre)/decay));float x=47+i*3.92f,y=214-93*amp;if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}
        p.setStyle(Paint.Style.STROKE);p.setColor(0xffd79af9);p.setStrokeWidth(1.8f);c.drawPath(path,p);
        int repeats=file(0x7c),delay=f16(0xcc);p.setColor(0xff79e4f4);for(int i=0;i<=repeats;i++){float pos=509+i*delay*392/1000f;if(pos>901)break;float amp=(float)(file(0x7b)/100.0*Math.pow(.7,i));c.drawLine(pos,214,pos,214-amp*93,p);}p.setStyle(Paint.Style.FILL);drawText(c,"OPEN REVERB EQ",380,127,9,0xffd79af9);drawText(c,"OPEN ECHO EQ",843,127,9,0xff79e4f4);
    }
    private static float logNorm(int hz){return GraphMath.frequencyPosition(hz);}
    private static int fromLog(float t){return GraphMath.frequency(t);}
    private float eqX(int b){return 42+655*logNorm(State.hz(m,eqSection,b));}
    private float eqY(int b){return 205.5f-State.gain(m,eqSection,b)/10f*231/48;}
    // Reuse the same canonical crossover fields and command paths as the dedicated editor.
    private int eqCutoff(boolean hp){return eqSection<7?f16(xoField(eqSection,hp)):f16((eqSection==7?0xc0:0xc4)+(hp?0:2));}
    private int eqFilter(boolean hp){return eqSection<7?read(xoType(eqSection,hp)):2;}
    private float xoX(boolean hp){return 42+655*GraphMath.clamp(logNorm(eqCutoff(hp)),0,1);}
    private float xoHandleX(boolean hp){return GraphMath.clamp(xoX(hp),70,669);}
    private float xoHandleY(boolean hp){return hp?107:134;}
    private void moveEqCutoff(boolean hp,int f,boolean end){
        if(eqSection<7){crossover(eqSection,hp,f,eqFilter(hp),end);return;}
        boolean rev=eqSection==7;int field=(rev?0xc0:0xc4)+(hp?0:2);
        int hz=clamp(f,hp?20:4000,hp?1000:16000);
        edit(rev?"reverb":"echo",b->{State.putFile16(b,field,hz);return rev?State.reverb(b):State.echo(b);},end);
    }
    private void drawXoHandle(Canvas c,boolean hp){
        float x=xoHandleX(hp),anchor=xoX(hp),y=xoHandleY(hp);int type=eqFilter(hp),color=hp?GraphicEditor.HP:GraphicEditor.LP;
        if(type<=0||type>7)color=0xff76888e;
        p.setColor(color);p.setStrokeWidth(.85f);c.drawLine(anchor,y+10,anchor,174,p);
        int save=c.save();c.scale(viewport.unit/viewport.sx,viewport.unit/viewport.body,x,y);
        p.setColor(0xff102126);p.setStyle(Paint.Style.FILL);c.drawRoundRect(x-26,y-9,x+26,y+9,6,6,p);
        p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.2f);c.drawRoundRect(x-26,y-9,x+26,y+9,6,6,p);p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);p.setTextSize(8.4f);p.setColor(color);
        String text=(hp?"HP ":"LP ")+(type==0?"OFF":type>7?"?":hz(eqCutoff(hp)));
        c.drawText(text,x,y-(p.ascent()+p.descent())/2,p);c.restoreToCount(save);
    }
    private void drawEq(Canvas c){
        int count=State.EQ_COUNTS[eqSection]; boolean bypass=State.eqBypassed(m,eqSection);
        p.setStyle(Paint.Style.FILL);p.setColor(0xff0a1115);c.drawRect(42,90,697,321,p);
        for(int hz:new int[]{20,50,100,200,500,1000,2000,5000,10000,20000}){
            float x=42+655*logNorm(hz);p.setColor(0xff202b33);p.setStrokeWidth(.65f);c.drawLine(x,90,x,321,p);
            drawText(c,hz>=1000?(hz/1000)+"k":""+hz,x,336,9,0xffa8b8bc);
        }
        for(int db=-24;db<=24;db+=6){float y=205.5f-db*231/48;p.setColor(db==0?0xff465b61:0xff202b33);p.setStrokeWidth(db==0?1.2f:.7f);c.drawLine(42,y,697,y,p);drawText(c,(db>0?"+":"")+db,27,y+3,9,0xffa8b8bc);}
        // Responses retain the previous DSP model. Individual areas are fill-only,
        // selected band is painted last; the sum remains the single dominant stroke.
        float[] total=responsePaint.total();int save=c.save();c.clipRect(42,90,697,321);
        for(int order=0;order<count;order++){int b=order<count-1?(order<band?order:order+1):band;
            int hz=State.hz(m,eqSection,b),q=State.q(m,eqSection,b),gain=State.gain(m,eqSection,b),type=State.type(m,eqSection,b);
            int[] key=curveKeys[b];float[] work=eqCurves[b];
            if(key[0]!=hz||key[1]!=q||key[2]!=gain||key[3]!=type){
                key[0]=hz;key[1]=q;key[2]=gain;key[3]=type;
                double[] co=biquad(hz,q/10.0,gain/10.0,type);
                for(int i=0;i<work.length;i++)work[i]=(float)response(co,ResponsePaint.frequency(i));
            }
            if(!bypass)for(int i=0;i<work.length;i++)total[i]+=work[i];
            responsePaint.area(c,work,42,90,697,321,205.5f,231/48f,colors[b],bypass?22:b==band?160:69);
        }
        for(int filter=0;filter<2;filter++){boolean hp=filter==0;int type=eqFilter(hp),cutoff=eqCutoff(hp);
            if(type<=0||type>7)continue;
            int j=10+filter;int[] key=curveKeys[j];float[] work=eqCurves[j];
            if(key[0]!=cutoff||key[1]!=type){
                key[0]=cutoff;key[1]=type;
                for(int i=0;i<work.length;i++)work[i]=(float)GraphMath.crossover(type,hp,cutoff,ResponsePaint.frequency(i));
            }
            for(int i=0;i<work.length;i++)total[i]+=work[i];
            responsePaint.area(c,work,42,90,697,321,205.5f,231/48f,hp?GraphicEditor.HP:GraphicEditor.LP,60);
        }
        responsePaint.glow(c,total,42,697,205.5f,231/48f,0xff9ffaff);c.restoreToCount(save);
        for(int order=0;order<count;order++){int b=order<count-1?(order<band?order:order+1):band;float x=eqX(b),y=eqY(b);int hs=c.save();c.scale(viewport.unit/viewport.sx,viewport.unit/viewport.body,x,y);p.setStyle(Paint.Style.FILL);if(b==band){p.setColor((colors[b]&0xffffff)|0x22000000);c.drawCircle(x,y,17,p);}p.setColor(0xff102126);c.drawCircle(x,y,12,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(b==band?2.5f:1.5f);p.setColor(colors[b]);c.drawCircle(x,y,12,p);p.setStyle(Paint.Style.FILL);p.setTextSize(10);p.setTextAlign(Paint.Align.CENTER);c.drawText(""+(b+1),x,y-(p.ascent()+p.descent())/2,p);c.restoreToCount(hs);
            float w=714f/count,left=8+b*w;p.setColor(b==band?0xff22373d:0xff10181b);c.drawRoundRect(left,358,left+w-4,398,4,4,p);
            p.setColor(colors[b]);c.drawRect(left,358,left+w-4,359,p);drawText(c,"B"+(b+1)+" "+hz(State.hz(m,eqSection,b)),left+(w-4)/2,371,10,colors[b]);drawText(c,db(State.gain(m,eqSection,b)/10.0),left+(w-4)/2,389,10,0xffdce4e6);
        }
        drawXoHandle(c,true);drawXoHandle(c,false);
        if(bypass)drawText(c,"PEQ BYPASSED",369,108,11,0xffffbb82);
    }
    private void outputBox(Canvas c,float l,float t,float r,float b,int color){p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);c.drawRoundRect(l,t,r,b,4,4,p);}
    private int zoneColor(){return OutputProfile.COLORS[zone];}
    private float outputX(boolean hp){return XL+(XR-XL)*GraphMath.clamp(logNorm(f16(xoField(zone+3,hp))),0,1);}
    private float outputHandleX(boolean hp){return GraphMath.clamp(outputX(hp),XL+35,XR-35);}
    private float outputHandleY(boolean hp){return hp?151:151;}
    private void outputCutoff(Canvas c,boolean hp){
        int s=zone+3,type=read(xoType(s,hp)),color=zoneColor();
        if(type<=0||type>7)color=0xff7e9095;
        float anchor=outputX(hp),x=outputHandleX(hp),y=outputHandleY(hp);
        // With nearly coincident cutoffs, park each label in a separate lane.
        if(Math.abs(outputHandleX(true)-outputHandleX(false))<72)y=hp?143:158;
        p.setColor((color&0xffffff)|0xb5000000);p.setStrokeWidth(1);c.drawLine(anchor,XT,anchor,XB,p);
        int saved=c.save();c.scale(viewport.unit/viewport.sx,viewport.unit/viewport.body,x,y);
        outputBox(c,x-34,y-8,x+34,y+8,0xff142228);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);p.setColor(color);c.drawRoundRect(x-34,y-8,x+34,y+8,4,4,p);p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(8.8f);
        c.drawText((hp?"HP ":"LP ")+(type==0?"OFF":type>7?"?":hz(f16(xoField(s,hp)))),x,y-(p.ascent()+p.descent())/2,p);c.restoreToCount(saved);
    }
    private float outputLabelY(boolean hp){return Math.abs(outputHandleX(true)-outputHandleX(false))<72?(hp?143:158):151;}
    private void drawOutput(Canvas c){
        int s=zone+3,accent=zoneColor(),base=new int[]{0xd4,0xd8,0xdc,0xde}[zone];
        outputBox(c,270,59,924,397,0xff131d21);
        p.setColor(0xff3c4b50);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(.75f);c.drawRoundRect(270,59,924,397,5,5,p);p.setStyle(Paint.Style.FILL);
        outputBox(c,8,59,260,397,0xff131d21);
        drawText(c,"OUTPUT GROUPS",134,78,12,0xffb7c7cd);
        drawOutputControl(c,19,87,130,116,"KTV",!dlmsMode);
        drawOutputControl(c,138,87,249,116,"DLMS",dlmsMode);
        for(int row=0;row<4;row++){
            int z=OutputProfile.rowZone(dlmsMode,row),col=OutputProfile.COLORS[z];float y=123+row*66;
            outputBox(c,19,y,249,y+60,z==zone?0xff21393d:0xff101a1e);
            p.setColor(col);c.drawRect(19,y+1,22,y+59,p);
            if(z==zone){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);c.drawRoundRect(19,y,249,y+60,4,4,p);p.setStyle(Paint.Style.FILL);}
            String name=a.outputName(m,z);
            drawOutputText(c,name,31,y+21,13,col,Paint.Align.LEFT,139);
            drawOutputText(c,db(State.volume(m,z+3)),237,y+21,12,col,Paint.Align.RIGHT,72);
            String channel=(name.equalsIgnoreCase(OutputProfile.PHYSICAL[z])?"":OutputProfile.PHYSICAL[z]+" · ")+(z<2?"L/R":"MONO");
            drawOutputText(c,channel,31,y+43,9,0xff93a7ae,Paint.Align.LEFT,92);
            int ht=read(xoType(z+3,true)),lt=read(xoType(z+3,false));
            drawOutputText(c,(ht==0?"OFF":hz(f16(xoField(z+3,true))))+" – "+(lt==0?"OFF":hz(f16(xoField(z+3,false)))),237,y+43,10,0xffd2e0e2,Paint.Align.RIGHT,126);
        }
        p.setTypeface(scene.editorTypeface());
        String selectedName=a.outputName(m,zone), physical=OutputProfile.PHYSICAL[zone];
        drawOutputText(c,selectedName+(selectedName.equalsIgnoreCase(physical)?"":" · "+physical)+(zone<2?" L/R":" MONO"),283,82,14,accent,Paint.Align.LEFT,dlmsMode?300:610);
        if(OutputProfile.showPresetMenu(dlmsMode)){
            drawText(c,"ALL OUTPUTS",645,80,10,0xffa6c4c9);
            String caption="CROSSOVER PRESET";
            if(a.session.hasPreview())for(int i=0;i<OutputProfile.PRESETS.length;i++)if(OutputProfile.PRESETS[i].equals(a.selectedFile))caption="CROSSOVER · "+(i==0?"2.5K":i==1?"3.0K":"4.0K");
            drawOutputControl(c,711,65,912,90,caption+"  ▾",xoMenu);
        }
        String[] labels={"VOLUME",zone<2?"LEFT DELAY":"DELAY",zone<2?"RIGHT DELAY":"EQUIVALENT PATH"};
        String[] values={db(State.volume(m,s)),f16(base)+" ms",zone<2?f16(base+2)+" ms":String.format(Locale.US,"%.2f m",GraphMath.delayMetres(f16(base)))};
        for(int i=0;i<3;i++){float l=282+i*176;outputBox(c,l,94,l+166,132,0xff0d171c);drawText(c,labels[i],l+83,104,9,0xff91a6ac);drawText(c,values[i],l+83,120,14,i==0?accent:i==1?GraphicEditor.HP:GraphicEditor.LP);}
        drawHardwareKey(c,816,94,96,38,"RENAME",false,accent);
        outputBox(c,XL,XT,XR,XB,0xff0a1115);
        for(int f:new int[]{20,50,100,200,500,1000,2000,5000,10000,20000}){float x=XL+(XR-XL)*logNorm(f);p.setColor(0xff26343a);p.setStrokeWidth(.6f);c.drawLine(x,XT,x,XB,p);drawText(c,f>=1000?(f/1000)+"k":""+f,x,XB+12,9,0xff8fa6ae);}
        for(int d=0;d>=-60;d-=12){float y=XT-d*(XB-XT)/60;p.setColor(d==0?0xff46636d:0xff29363c);p.setStrokeWidth(.7f);c.drawLine(XL,y,XR,y,p);drawText(c,""+d,294,y,9,0xff95aab0);}
        for(int z=0;z<4;z++)if(z!=zone&&OutputProfile.showCurve(dlmsMode,zone,z))responsePaint.outputCurve(c,XL,XT,XR,XB,outputCurves.get(m,z),OutputProfile.COLORS[z],false);
        responsePaint.outputCurve(c,XL,XT,XR,XB,outputCurves.get(m,zone),accent,true);outputCutoff(c,true);outputCutoff(c,false);
        if(dlmsMode&&OutputProfile.pro(m)){
            CrossoverSafety.Report estimate=crossoverSafety.analyze(m);
            drawOutputText(c,estimate.message(),322,335,9,estimate.notable()?0xffffb37d:0xff9dcec7,Paint.Align.LEFT,412);
        }else drawText(c,"Drag selected HP / LP",535,334,10,0xff95aab0);
        if(dlmsMode&&OutputProfile.pro(m)&&a.session.hasPreview()&&!online())drawOutputControl(c,748,320,902,344,"LINK EDGES · PREVIEW",linkPreview);
        String[] keys={"EQ","COMP","ROUTING","FILTERS"};
        for(int i=0;i<4;i++)drawHardwareKey(c,282+i*158,351,148,38,keys[i],false,accent);
        if(dlmsMode&&xoMenu)drawCrossoverMenu(c);
    }
    private void drawOutputControl(Canvas c,float l,float t,float r,float b,String label,boolean active){
        outputBox(c,l,t,r,b,active?0xff215a56:0xff1e2d33);
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(active?1.25f:.8f);p.setColor(active?0xff62e8cf:0xff485e66);
        c.drawRoundRect(l+.5f,t+.5f,r-.5f,b-.5f,4,4,p);
        p.setStyle(Paint.Style.FILL);
        if(active){p.setColor(0xff7af4dc);c.drawRoundRect(l+10,b-3,r-10,b-1,1,1,p);}
        p.setTypeface(scene.editorTypeface());p.setTextSize(11);
        drawOutputText(c,label,(l+r)/2,(t+b)/2-(p.ascent()+p.descent())/2*viewport.unit/viewport.body,11,active?0xffefffff:0xffc2d3d7,Paint.Align.CENTER,r-l-14);
    }
    private void drawOutputText(Canvas c,String t,float x,float y,float size,int color,Paint.Align align,float maxWidth){
        p.setShader(null);p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextAlign(align);p.setTextSize(size);
        int save=c.save();float sx=viewport.unit/viewport.sx;c.scale(sx,viewport.unit/viewport.body,x,y);
        float available=maxWidth/sx,w=p.measureText(t);if(w>available)p.setTextSize(Math.max(6,size*available/w));
        c.drawText(t,x,y,p);c.restoreToCount(save);
    }
    private void drawCrossoverMenu(Canvas c){
        outputBox(c,700,92,915,211,0xff081015);outputBox(c,696,88,912,207,0xff18282e);
        p.setStyle(Paint.Style.STROKE);p.setColor(0xff54858c);p.setStrokeWidth(1);c.drawRoundRect(696,88,912,207,4,4,p);p.setStyle(Paint.Style.FILL);
        for(int i=0;i<3;i++){
            float y=91+i*38;boolean selected=a.session.hasPreview()&&OutputProfile.PRESETS[i].equals(a.selectedFile);
            if(selected)outputBox(c,700,y,908,y+35,0xff244647);
            drawOutputText(c,"LR24 · "+(i==0?"2.5 kHz":i==1?"3.0 kHz":"4.0 kHz"),708,y+13,11,selected?0xff75ffdb:0xffd9eeee,Paint.Align.LEFT,191);
            drawOutputText(c,OutputProfile.LABELS[i].substring(7),708,y+28,9,0xff9bb5b8,Paint.Align.LEFT,191);
        }
    }
    private void drawText(Canvas c,String t,float x,float y,float size,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);int save=c.save();c.scale(viewport.unit/viewport.sx,viewport.unit/viewport.body,x,y);c.drawText(t,x,y,p);c.restoreToCount(save);}
    static double[] biquad(double f,double q,double gain,int type){
        f=Math.min(23500,Math.max(20,f));q=Math.max(.1,q);double A=Math.pow(10,gain/40),w=2*Math.PI*f/48000,cos=Math.cos(w),sin=Math.sin(w),alpha=sin/(2*q);
        if(type==0)return new double[]{1+alpha*A,-2*cos,1-alpha*A,1+alpha/A,-2*cos,1-alpha/A};
        double k=2*Math.sqrt(A)*alpha;
        if(type==16)return new double[]{A*((A+1)-(A-1)*cos+k),2*A*((A-1)-(A+1)*cos),A*((A+1)-(A-1)*cos-k),(A+1)+(A-1)*cos+k,-2*((A-1)+(A+1)*cos),(A+1)+(A-1)*cos-k};
        return new double[]{A*((A+1)+(A-1)*cos+k),-2*A*((A-1)+(A+1)*cos),A*((A+1)+(A-1)*cos-k),(A+1)-(A-1)*cos+k,2*((A-1)-(A+1)*cos),(A+1)-(A-1)*cos-k};
    }
    static double response(double[] b,double f){double w=2*Math.PI*f/48000,c1=Math.cos(w),s1=Math.sin(w),c2=Math.cos(2*w),s2=Math.sin(2*w);double nr=b[0]+b[1]*c1+b[2]*c2,ni=-b[1]*s1-b[2]*s2,dr=b[3]+b[4]*c1+b[5]*c2,di=-b[4]*s1-b[5]*s2;return 10*Math.log10(Math.max(1e-18,(nr*nr+ni*ni)/Math.max(1e-18,dr*dr+di*di)));}
    private void edit(String key,Function<byte[],byte[]> fn,boolean immediate){a.session.edit(key,fn,immediate);m=a.session.state();}
    private String group(int i){return i==0?"music":i==1?"mic":i==2?"effect":"output"+(i-3);}
    private void volume(int i,double v,boolean end){edit(group(i),b->State.setVolume(b,i,v),end);}
    private void eq(int b,int hz,int q,int gain,boolean end){int s=eqSection;if(m!=null&&hz==State.hz(m,s,b)&&q==State.q(m,s,b)&&gain==State.gain(m,s,b)){if(end)a.session.finishEdits();return;}edit("eq"+s+":"+b,z->State.setEq(z,s,b,hz,q,gain),end);}
    private int xoField(int s,boolean hp){if(s<2)return hp?0x98:0x9a;if(s==2)return hp?0x9c:0x9e;return 0xa0+(s-3)*8+(hp?0:4);}
    private int xoType(int s,boolean hp){if(s<2)return hp?0x13:0x14;if(s==2)return hp?7:8;return new int[]{0x2c,0x40,0x54,0x68}[s-3]+(hp?0:2);}
    private int xoSelector(int s,boolean hp){int base=s<2?0:s==2?2:new int[]{4,8,12,14}[s-3];return base+(hp?0:1);}
    private void crossover(int s,boolean hp,int freq,int type,boolean end){
        if(type<0||type>7){if(end)a.message("Filter type is not known from readback");return;}
        edit("xo"+s+hp,b->{int tail=s<2?u(b[0x16]):s==2?u(b[0x1b]):0;State.putFile16(b,xoField(s,hp),freq);b[xoType(s,hp)]=(byte)type;return frame(0x11,xoSelector(s,hp),type,freq&255,freq>>8,tail);},end);
    }
    private GraphicEditor.Param param(String name,String unit,int lo,int hi,int color,boolean log,java.util.function.IntSupplier read,GraphicEditor.Change change){
        return new GraphicEditor.Param(name,unit,lo,hi,color,log,read,change);
    }
    private void open(String title,int kind,GraphicEditor.Param[] params,GraphicEditor.Param[] filters){
        editor=new GraphicEditor(title,kind,params,filters,()->{editor=null;invalidate();},scene.editorTypeface(),kind==GraphicEditor.DELAY?scene.image("dlms-v72-speaker-skeleton.png"):null);drag=-1;invalidate();
    }
    private void crossoverDialog(int s){
        if(s>=7){fxDetails(s==7?0:1);return;}
        GraphicEditor.Param[] values=new GraphicEditor.Param[2],types=new GraphicEditor.Param[2];
        for(int i=0;i<2;i++){final boolean hp=i==0;String name=hp?"HIGH PASS":"LOW PASS";int color=hp?GraphicEditor.HP:GraphicEditor.LP;
            values[i]=param(name,"Hz",20,20000,color,true,()->f16(xoField(s,hp)),(v,end)->crossover(s,hp,v,read(xoType(s,hp)),end));
            types[i]=param(name,"",0,7,color,false,()->read(xoType(s,hp)),(v,end)->crossover(s,hp,f16(xoField(s,hp)),v,end));
        }
        open(sectionName(s)+" · CROSSOVER",GraphicEditor.CROSSOVER,values,types);
    }
    private void compareEq(){
        if(m==null){need();return;}
        int s=eqSection;byte[] previous=compare[s];int off=State.EQ_OFF[s],n=State.EQ_COUNTS[s]*5;
        compare[s]=Arrays.copyOfRange(m,off,off+n);
        if(previous==null){a.message("A captured · adjust EQ, then tap A/B to compare");return;}
        for(int i=0;i<State.EQ_COUNTS[s];i++){final int b=i,p=i*5;edit("eq"+s+":"+b,mem->{int hz=u16(previous,p),q=u(previous[p+2]),t=u(previous[p+3])&0x30,g=((u(previous[p+3])&128)!=0?-1:1)*u(previous[p+4]);int dst=State.eqOffset(s,b);System.arraycopy(previous,p,mem,dst,5);return Protocol.eq(State.EQ_IDS[s],b,hz,q,t,g);},i==State.EQ_COUNTS[s]-1);}
        a.message("A/B switched");
    }
    private void eqPage(int s){eqBack=screen;eqSection=s;band=0;page(1);}
    private void micComp(){compressor(-1);}
    private void compressor(int z){
        int base=z<0?0:State.outputBase(z);
        String[] names={"THRESHOLD","RATIO","ATTACK","RELEASE"},units={"dB","ratio","ms","0.1s"};
        int[] offsets=z<0?new int[]{0xf,0x10,0x11,0x12}:new int[]{base+12,base+13,base+14,base+15};
        int[] lo={-50,1,1,1},hi={0,100,100,50};
        GraphicEditor.Param[] ps=new GraphicEditor.Param[4];
        for(int i=0;i<4;i++){final int j=i,off=offsets[i],bias=i==0?50:0;
            ps[i]=param(names[i],units[i],lo[i],hi[i],i==0?GraphicEditor.AMBER:GraphicEditor.CYAN,i==1,
                ()->(z<0?read(off):file(off))-bias,(v,end)->edit(z<0?"mic":"output"+z,b->{if(z<0)b[off]=(byte)(v+bias);else State.put(b,off,v+bias);return z<0?State.mic(b):State.output(b,z);},end));
        }
        open((z<0?"MIC":sectionName(z+3))+" · COMPRESSOR",GraphicEditor.COMPRESSOR,ps,null);
    }
    private void outputDetail(int kind){
        int z=zone,base=State.outputBase(z);
        if(kind==0){eqPage(z+3);return;}if(kind==3){crossoverDialog(z+3);return;}if(kind==1){compressor(z);return;}
        String[] names={"MIC","MUSIC","REVERB","ECHO"};int[] offsets={4,6,8,10};
        GraphicEditor.Param[] ps=new GraphicEditor.Param[4];
        for(int i=0;i<4;i++){final int f=base+offsets[i];ps[i]=param(names[i],"%",0,100,colors[i],false,()->file(f),(v,end)->edit("output"+z,b->{State.put(b,f,v);return State.output(b,z);},end));}
        open(sectionName(z+3)+" · MIX ROUTING",GraphicEditor.ROUTING,ps,null);
    }
    private void anti(){open("MIC · ANTI-FEEDBACK",GraphicEditor.LEVEL,new GraphicEditor.Param[]{param("SUPPRESSION LEVEL","",0,4,GraphicEditor.AMBER,false,()->read(0x1b),(v,end)->edit("mic",b->{b[0x1b]=(byte)v;return State.mic(b);},end))},null);}
    private void delay(int side){
        int z=zone,n=z<2?2:1,base=new int[]{0xd4,0xd8,0xdc,0xde}[z];
        GraphicEditor.Param[] ps=new GraphicEditor.Param[n];
        for(int i=0;i<n;i++){final int f=base+2*i;ps[i]=param(n==1?"DELAY":i==0?"LEFT":"RIGHT","ms",0,50,i==0?GraphicEditor.HP:GraphicEditor.LP,false,()->f16(f),(v,end)->edit("output"+z,b->{State.putFile16(b,f,v);return State.output(b,z);},end));}
        open(sectionName(z+3)+" · DELAY",GraphicEditor.DELAY,ps,null);
    }
    private void fxDetails(int type){
        boolean rev=type==0;String key=rev?"reverb":"echo";
        int[] fs=rev?new int[]{0xc0,0xc2}:new int[]{0xc4,0xc6,0x80,0xce,0x82};
        String[] names={"HIGH PASS","LOW PASS","DIRECT","LEFT PRE-DELAY","RIGHT PRE-DELAY"};
        String[] units={"Hz","Hz","%","ms","%"};
        int[] lo={20,4000,0,0,-50},hi={1000,16000,100,100,50};
        GraphicEditor.Param[] ps=new GraphicEditor.Param[fs.length];
        for(int i=0;i<fs.length;i++){final int j=i,f=fs[i];boolean scalar=i==2||i==4;int bias=i==4?50:0;
            ps[i]=param(names[i],units[i],lo[i],hi[i],i==0?GraphicEditor.HP:GraphicEditor.LP,i<2,()->scalar?file(f)-bias:f16(f),(v,end)->edit(key,b->{if(scalar)State.put(b,f,v+bias);else State.putFile16(b,f,v);return rev?State.reverb(b):State.echo(b);},end));
        }
        open((rev?"REVERB":"ECHO")+" · FILTERS",GraphicEditor.FX_FILTER,ps,null);
    }
    private void scalar(String title,GraphicEditor.Param value){open(title,GraphicEditor.LEVEL,new GraphicEditor.Param[]{value},null);}
    private void fxSlider(int i,float t,boolean end){
        int[] fields={0x74,0x76,0xc8,0xca,0x7b,0x7c,0xcc,0x81},lo={0,0,500,0,0,0,0,0},hi={100,100,5000,100,100,10,1000,100};
        int v=Math.round(lo[i]+Math.max(0,Math.min(1,t))*(hi[i]-lo[i]));boolean rev=i<4;int f=fields[i];
        edit(rev?"reverb":"echo",b->{if(i==2||i==3||i==6)State.putFile16(b,f,v);else State.put(b,f,v);return rev?State.reverb(b):State.echo(b);},end);
    }
    private boolean inside(float x,float y,float l,float t,float r,float b){return x>=l&&x<=r&&y>=t&&y<=b;}
    private void tap(float x,float y){
        if(y<52&&x>=745&&a.session.connected()&&!online()){a.session.returnLive();return;}
        if(y<52&&x>=150&&x<745){int tab=(int)((x-150)/85);if(tab==1){eqBack=screen==1?0:screen;eqSection=2;band=1;}page(tab);return;}
        if(screen==0){
            int i=(int)((x-8)/131);if(i<0||i>6)return;
            if(x<8+i*131+70&&y>=100&&y<=240){int button=(int)((y-109)/43);if(i==0){if(button==1)eqPage(2);else page(7);}
                else if(i==1){if(button>=2)anti();else{mic=button;page(2);}}
                else if(i==2)page(3);else{zone=i-3;if(button==0)eqPage(i);else if(button==1){page(4);outputDetail(i==6?3:1);}else{page(4);delay(0);}}}
            return;
        }
        if(screen==1){
            if(y>=52&&y<88&&x<42){back();return;}
            if(y>=358&&x<722&&m!=null){band=clamp((int)((x-8)/(714f/State.EQ_COUNTS[eqSection])),0,State.EQ_COUNTS[eqSection]-1);invalidate();return;}
            if(y>=358&&x>=727&&x<823){crossoverDialog(eqSection);return;}
            if(y>=358&&x>=827&&x<924){compareEq();return;}
            if(inside(x,y,728,257,820,301)){if(m!=null)eq(band,State.hz(m,eqSection,band),State.q(m,eqSection,band),0,true);else need();return;}
            if(inside(x,y,823,257,915,301)){int s=eqSection;edit("bypass",b->State.bypass(b,s),true);return;}
        }
        if(screen==2){if(y>=167&&y<=214&&x<260){mic=x<130?0:1;invalidate();return;}if(y>=222&&y<=264&&x<260){if(x>=130)anti();else edit("miclink",b->{boolean v=u(b[State.fileOff(0x92)])==0;State.put(b,0x92,v?1:0);return v?frame(0x3c,1,1,0x9e):frame(0x3c,0,0,0xc4);},true);return;}
            if(x>=280&&y>=98&&y<358){if(y<220){if(x<594)eqPage(mic);else micComp();}else {if(x<594)crossoverDialog(mic);else anti();}return;}
            if(inside(x,y,20,96,246,160))scalar("MIC · VOLUME",param("VOLUME","",0,Math.max(1,read(0xb)),GraphicEditor.LP,false,()->read(1),(v,end)->volume(1,v,end)));
        }
        if(screen==3&&inside(x,y,509,117,901,215)){eqPage(8);return;}
        if(screen==3&&inside(x,y,47,117,439,215)){eqPage(7);return;}
        if(screen==3&&y>=338&&y<388){if(x<315)fxDetails(0);else if(x<462)eqPage(7);else fxDetails(1);return;}
        if(screen==4){
            if(xoMenu){xoMenu=false;if(dlmsMode&&inside(x,y,696,91,912,205)){int index=clamp((int)((y-91)/38),0,2);a.selectProPreset(index);}invalidate();return;}
            if(inside(x,y,19,87,249,116)){boolean next=x>=134;if(next!=dlmsMode){dlmsMode=next;linkPreview=false;a.outputDlms(next);}invalidate();return;}
            if(OutputProfile.showPresetMenu(dlmsMode)&&inside(x,y,711,65,912,90)){xoMenu=true;invalidate();return;}
            if(x<260&&y>=123&&y<387){zone=OutputProfile.rowZone(dlmsMode,clamp((int)((y-123)/66),0,3));invalidate();return;}
            if(dlmsMode&&x>=748&&x<=902&&y>=320&&y<=344&&OutputProfile.pro(m)&&a.session.hasPreview()&&!online()){linkPreview=!linkPreview;invalidate();return;}
            if(y>=351&&y<=390&&x>=282&&x<=914){outputDetail(clamp((int)((x-282)/158),0,3));return;}
            if(y>=94&&y<=132&&x>=282&&x<=448){scalar(sectionName(zone+3)+" · LEVEL",param("LEVEL","0.5dB",State.OUTPUT_MIN_HALF_DB,State.OUTPUT_MAX_HALF_DB,GraphicEditor.AMBER,false,()->(int)(State.volume(m,zone+3)*2),(v,end)->volume(zone+3,v/2.0,end)));return;}
            if(y>=94&&y<=132&&x>=458&&x<800){if(zone<2||x<624)delay(x<624?0:1);return;}
            if(y>=94&&y<=132&&x>=816){a.renameOutput(m,zone);return;}
        }
        if(screen==5||screen==8){
            if(x<307&&y>=109&&y<361){int slot=1+2*(int)((y-109)/51)+(x>=158?1:0);if(slot<=10)a.recallSlot(slot);return;}
            if(y>=89&&y<132&&x>=325){if(x<439){page(5);return;}if(x<555){a.importFile();return;}if(x<671){a.chooseOfficialSource(false);return;}if(x<787){a.chooseOfficialSource(true);return;}a.importFile();return;}
            if(y>=136&&y<328&&x>=327){
                if(screen==5){
                    int[] rows={6573,6578,6583,6588,6598};
                    for(int i=0;i<PresetCatalog.BANKS;i++){
                        Scene.Node row=root.byId("198:"+rows[i]);
                        if(row!=null&&inside(x,y,row.ax(),row.ay(),row.ax()+row.w,row.ay()+row.h)){presetBank=i;page(8);return;}
                    }
                }else{
                    for(int i=0;i<PresetCatalog.BANK_SIZE;i++){
                        Scene.Node row=root.byId("200:"+(6248+5*i));
                        if(row!=null&&inside(x,y,row.ax(),row.ay(),row.ax()+row.w,row.ay()+row.h)){
                            a.selectOfficial(a.official[presetBank*PresetCatalog.BANK_SIZE+i]);return;
                        }
                    }
                }return;
            }
            if(y>=351&&y<=394&&x>=327){if(x<510)a.previewSelected();else if(x<707)a.saveFile();else a.sendFile();return;}
        }
        if(screen==6){
            if(inside(x,y,20,358,438,394)){a.privacy();return;}
            if(y>=173&&y<223&&x<447){if(x<225)a.find();else a.disconnect();return;}
            if(x>=465&&y>=97&&y<355){
                int row=(int)((y-97)/43);
                if(row==0)scalar("MUSIC · START VOLUME",param("START VOLUME","",0,84,GraphicEditor.LP,false,()->read(3),(v,end)->edit("music",b->{b[3]=(byte)v;return State.music(b);},end)));
                else if(row==1)edit("adj",b->{boolean on=u(b[0x8c])==0;b[0x8c]=(byte)(on?1:0);return frame(7,on?1:0,3);},true);
                else if(row>=4&&row<=5){int off=row==4?0x8e:0x8d;scalar("SYSTEM · RECORD LEVEL",param("LEVEL","",1,6,GraphicEditor.LP,false,()->read(off)+1,(v,end)->edit("record"+row,b->{b[off]=(byte)(v-1);return row==4?frame(0x3e,3,v-1,0x54):frame(0x3e,v-1,0,0);},end)));}
                else a.message("Bluetooth name editing requires device-specific confirmation");return;
            }
        }
        if(screen==7){
            if(y>=105&&y<=141&&x<520){int i=clamp((int)((x-20)/85),0,5);edit("music",b->{b[6]=(byte)i;return State.music(b);},true);return;}
            if(y>=98&&y<144&&x>550){int dir=x<650?-1:x>825?1:0;if(dir!=0)edit("music",b->{b[9]=(byte)clamp(u(b[9])+dir,0,14);return State.music(b);},true);return;}
            int row=toneHit(x,y);
            if(row>=2&&online()){eqPage(2);return;}
            if(row==1&&online()&&!toneEditable(1)){page(6);return;}
        }
    }
    private int identifyDrag(float x,float y){
        if(screen==0&&y>=102&&y<=356){int i=(int)((x-8)/131);if(i>=0&&i<7&&x>=8+i*131+70&&x<=8+i*131+106)return i;}
        if(screen==1&&m!=null&&x>=728&&x<=920&&y>=90&&y<=249)return y<142?51:y<198?52:53;
        if(screen==1&&m!=null&&inside(x,y,40,90,699,321)){
            for(int f=0;f<2;f++){boolean hp=f==0;
                if(Math.abs(x-xoHandleX(hp))<=29*viewport.unit/viewport.sx&&Math.abs(y-xoHandleY(hp))<=12*viewport.unit/viewport.body){
                    return hp?54:55;
                }}
            int nearest=-1;float dist=22*22;for(int i=0;i<State.EQ_COUNTS[eqSection];i++){float dx=(eqX(i)-x)*viewport.sx/viewport.unit,dy=(eqY(i)-y)*viewport.body/viewport.unit;float d=dx*dx+dy*dy;if(d<dist||(d==dist&&i==band)){dist=d;nearest=i;}}if(nearest<0)return -1;band=nearest;invalidate();return 50;}
        if(screen==2&&x>=20&&x<=246){if(y>=293&&y<=321)return 20;if(y>=340&&y<=367)return 21;}
        if(screen==3&&y>=260&&y<=333){int i=x<462?0:4;float xx=x<462?x:x-462;if(xx>=242)i++;else if(xx<20)return -1;if(y>=300)i+=2;return 30+i;}
        if(screen==4&&xoMenu)return -1;
        if(screen==4&&m!=null&&x>=XL-15&&x<=XR+15&&y>=136&&y<=XB+4){
            float dh=Math.abs(x-outputHandleX(true))+2*Math.abs(y-outputLabelY(true)),dl=Math.abs(x-outputHandleX(false))+2*Math.abs(y-outputLabelY(false));
            boolean hp=y<XT?dh<=dl:Math.abs(x-outputX(true))<=Math.abs(x-outputX(false));
            if(y<XT?Math.min(dh,dl)>42:Math.min(Math.abs(x-outputX(true)),Math.abs(x-outputX(false)))>24*viewport.unit/viewport.sx)return -1;return hp?40:41;
        }
        if(screen==7){if(y>=188&&y<=322&&x>=34&&x<=510){int i=clamp((int)((x-20)/85),0,5);return 60+i;}int row=toneHit(x,y);if(row>=0&&toneEditable(row))return 70+row;}
        return -1;
    }
    private void drag(float x,float y,boolean end){
        if(drag>=0&&drag<7){volume(drag,GraphMath.faderValue(drag,y),end);return;}
        if((drag==54||drag==55)&&m!=null){
            boolean hp=drag==54;
            int f=fromLog((x-42)/655f);if(f!=eqCutoff(hp))moveEqCutoff(hp,f,end);return;
        }
        if(drag>=51&&drag<=53&&m!=null){float t=GraphMath.clamp((x-742)/166,0,1);int hz=State.hz(m,eqSection,band),q=State.q(m,eqSection,band),g=State.gain(m,eqSection,band);if(drag==51)hz=fromLog(t);else if(drag==52)g=Math.round(t*480-240);else q=Math.round((float)Math.pow(250,t));eq(band,hz,q,g,end);return;}
        if(drag==50&&m!=null){
            int f=fromLog((x-42)/655f),g=clamp(Math.round((205.5f-y)/231*480),-240,240);int q=State.q(m,eqSection,band);eq(band,f,q,g,end);return;
        }
        if(drag==20||drag==21){int n=clamp(Math.round((x-20)/224*84),0,84),off=drag==20?0xb:0xa;edit("mic",b->{b[off]=(byte)n;if(off==0xb)b[1]=(byte)Math.min(u(b[1]),n);return State.mic(b);},end);return;}
        if(drag>=30&&drag<38){int i=drag-30;float l=(i>=4?462:0)+(i%2==0?21:242);fxSlider(i,(x-l)/204,end);return;}
        if(drag==40||drag==41){boolean hp=drag==40;int section=zone+3;
            int f=fromLog((x-XL)/(XR-XL));
            if(m!=null&&f!=f16(xoField(section,hp))){
                if(dlmsMode&&linkPreview&&a.session.linkPreviewEdge(zone,hp,f)){m=a.session.state();invalidate();}
                else crossover(section,hp,f,read(xoType(section,hp)),end);
            }return;
        }
        if(drag>=60&&drag<66){int i=Math.min(drag-60,4),v=clamp(Math.round((313-y)/118*24),0,24);edit("music",b->{b[0x16+i]=(byte)v;return State.music(b);},end);return;}
        if(drag>=70&&drag<=74&&m!=null){
            int row=drag-70,v=State.toneAt(row,(x-559)/350f);
            if(!toneEditable(row)||State.toneRaw(m,row)==v)return;
            if(row==0)edit("music",b->State.setGate(b,v),end);
            else if(row==1)edit("bass",b->State.setBass(b,v),end);
            else {a.session.editLocalTone(row,v);m=a.session.state();}
        }
    }
    private void beginAxes(float x,float y,long t){
        float ax=x,ay=y,lx=-1000,hx=2000,ly=-1000,hy=2000;
        if(m!=null&&drag>=0&&drag<7){ay=GraphMath.faderY(drag,State.volume(m,drag));ly=131;hy=331;}
        else if(drag==50){ax=eqX(band);ay=eqY(band);lx=42;hx=697;ly=90;hy=321;}
        else if(drag>=51&&drag<=53){float f=drag==51?logNorm(State.hz(m,eqSection,band)):drag==52?(State.gain(m,eqSection,band)+240)/480f:(float)(Math.log(State.q(m,eqSection,band))/Math.log(250));ax=742+166*f;lx=742;hx=908;}
        else if(drag==54||drag==55){ax=xoX(drag==54);lx=42;hx=697;}
        else if(drag==40||drag==41){ax=outputX(drag==40);lx=XL;hx=XR;}
        else if(drag==20||drag==21){ax=20+224*read(drag==20?0xb:0xa)/84f;lx=20;hx=244;}
        else if(drag>=30&&drag<38){int i=drag-30;float[] v={file(0x74)/100f,file(0x76)/100f,(f16(0xc8)-500)/4500f,f16(0xca)/100f,file(0x7b)/100f,file(0x7c)/10f,f16(0xcc)/1000f,file(0x81)/100f};lx=(i>=4?462:0)+(i%2==0?21:242);hx=lx+204;ax=lx+204*v[i];}
        else if(drag>=60&&drag<66){ay=313-118*read(0x16+Math.min(drag-60,4))/24f;ly=195;hy=313;}
        else if(drag>=70&&drag<=74){lx=559;hx=909;ax=lx+350*State.tonePosition(drag-70,State.toneRaw(m,drag-70));}
        touchX.begin(x,ax,viewport.sx/viewport.unit,lx,hx,t);
        touchY.begin(y,ay,viewport.body/viewport.unit,ly,hy,t);
    }
    private float pinchCoordinate(MotionEvent e,int i,int j){
        return 120f*(float)Math.log(Math.max(8,Math.hypot(e.getX(i)-e.getX(j),e.getY(i)-e.getY(j))/viewport.unit));
    }
    private void moveTouch(MotionEvent e,int index){
        if(drag<0||m==null||index<0)return;
        long t=e.getEventTime();
        if(secondary>=0&&drag==50){int j=e.findPointerIndex(secondary);if(j>=0){
            float v=touchQ.move(pinchCoordinate(e,index,j),t);
            if(touchQ.moved()){int q=clamp(Math.round((float)Math.exp(v/120f)),1,250);eq(band,State.hz(m,eqSection,band),q,State.gain(m,eqSection,band),false);}
            return;
        }}
        float oldX=touchX.position(),oldY=touchY.position();
        float x=touchX.move(viewport.inverseX(e.getX(index)),t);
        float y=touchY.move(viewport.inverseY(e.getY(index)),t);
        boolean vertical=(drag>=0&&drag<7)||(drag>=60&&drag<66);
        if((!vertical&&x!=oldX)||((vertical||drag==50)&&y!=oldY))drag(x,y,false);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        m=a.session.state();int action=e.getActionMasked();
        float x=viewport.inverseX(e.getX()),y=viewport.inverseY(e.getY());
        if(swallowEditorRelease){if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)swallowEditorRelease=false;return true;}
        if(editor!=null){
            if(action==MotionEvent.ACTION_DOWN){gestureGeneration=a.session.editorGeneration();primary=e.getPointerId(0);if(y<52){editor=null;swallowEditorRelease=true;tap(x,y);invalidate();return true;}}
            if(gestureGeneration!=a.session.editorGeneration()){editor.cancel();return true;}
            int i=e.findPointerIndex(primary);
            if(action==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(e.getActionIndex())==primary){editor.cancel();primary=-1;a.session.finishEdits();return true;}
            if(action==MotionEvent.ACTION_CANCEL){editor.cancel();a.session.finishEdits();return true;}
            if(i>=0&&(action==MotionEvent.ACTION_DOWN||action==MotionEvent.ACTION_MOVE||action==MotionEvent.ACTION_UP)){
                GraphicEditor current=editor;current.touch(action,viewport.inverseX(e.getX(i)),viewport.inverseY(e.getY(i)),e.getEventTime());if(editor==null&&action==MotionEvent.ACTION_DOWN)swallowEditorRelease=true;
                if(action==MotionEvent.ACTION_UP)a.session.finishEdits();invalidate();
            }return true;
        }
        if(action==MotionEvent.ACTION_DOWN){gestureGeneration=a.session.editorGeneration();primary=e.getPointerId(0);secondary=-1;multiTouch=false;downX=x;downY=y;drag=m==null?-1:identifyDrag(x,y);beginAxes(x,y,e.getEventTime());return true;}
        if(gestureGeneration!=a.session.editorGeneration()){drag=-1;primary=secondary=-1;return true;}
        int i=e.findPointerIndex(primary);
        if(action==MotionEvent.ACTION_POINTER_DOWN){multiTouch=true;if(drag==50&&secondary<0&&i>=0&&m!=null){
            int j=e.getActionIndex();secondary=e.getPointerId(j);
            touchQ.begin(pinchCoordinate(e,i,j),120f*(float)Math.log(Math.max(1,State.q(m,eqSection,band))),1,0,120f*(float)Math.log(250),e.getEventTime());
        }return true;}
        if(action==MotionEvent.ACTION_POINTER_UP){
            int lifted=e.getPointerId(e.getActionIndex());
            if(lifted==primary||lifted==secondary){
                moveTouch(e,i);int survivor=lifted==primary?secondary:primary;
                if(survivor<0||e.findPointerIndex(survivor)<0)for(int j=0;j<e.getPointerCount();j++)if(j!=e.getActionIndex()){survivor=e.getPointerId(j);break;}
                primary=survivor;secondary=-1;int j=e.findPointerIndex(primary);
                if(j>=0&&m!=null)beginAxes(viewport.inverseX(e.getX(j)),viewport.inverseY(e.getY(j)),e.getEventTime());
            }return true;
        }
        if(action==MotionEvent.ACTION_MOVE){moveTouch(e,i);return true;}
        if(action==MotionEvent.ACTION_UP){
            if(drag>=0){moveTouch(e,i);
                if(!multiTouch&&!touchX.moved()&&!touchY.moved()&&(drag==54||drag==55||drag==40||drag==41))crossoverDialog(screen==1?eqSection:zone+3);
                a.session.finishEdits();
            }else if(!multiTouch&&i>=0&&Math.hypot((x-downX)*viewport.sx/viewport.unit,(y-downY)*viewport.body/viewport.unit)<12)tap(x,y);
            drag=-1;primary=secondary=-1;performClick();return true;
        }
        if(action==MotionEvent.ACTION_CANCEL){drag=-1;primary=secondary=-1;a.session.finishEdits();return true;}return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
