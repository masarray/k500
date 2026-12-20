package com.sonkupik.k500;

import android.graphics.*;
import android.view.*;
import android.app.AlertDialog;
import java.util.*;
import java.util.function.Function;
import static com.sonkupik.k500.Protocol.*;

/** Stable native design-space nodes; pointer capture does not depend on model rebuild. */
final class PanelView extends View implements Scene.Overlay {
    final MainActivity a;final Scene scene;Scene.Node root;
    int screen=0,zone=0,mic=0,eqSection=2,band=1,focus=0;
    Viewport viewport=new Viewport(932,430);byte[] m;
    final Map<String,String> texts=new HashMap<>();final Map<String,Float> dys=new HashMap<>(),dxs=new HashMap<>(),widths=new HashMap<>();
    final Set<String> hidden=new HashSet<>();
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    final int[] colors={0xffffb85b,0xffff6596,0xfff4d959,0xff9be575,0xff42e7ba,0xff3cdaff,0xffad7dff,0xfffa9467,0xffd8f991,0xfff0a9fd};
    final String[] mixValues={"197:6148","197:6181","197:6214","197:6244","197:6275","197:6306","197:6337"};
    final String[] mixCaps={"197:6174","197:6207","197:6237","197:6268","197:6299","197:6330","197:6361"};
    int drag=-1,gestureGeneration=-1;float downX,downY,pinch0;int q0;
    final byte[][] compare=new byte[9][];boolean lastOnline;
    boolean eqGesture=false;float lastX,lastY;
    PanelView(MainActivity activity,Scene s){super(activity);a=activity;scene=s;root=scene.pages.get(Scene.IDS[0]);setFocusable(true);setContentDescription("K500 control console");}
    void page(int n){screen=n;root=scene.pages.get(Scene.IDS[n]);drag=-1;if(n==1){band=Math.min(band,State.EQ_COUNTS[eqSection]-1);}invalidate();}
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
    private void bindings(){
        texts.clear();dys.clear();dxs.clear();widths.clear();hidden.clear();
        boolean now=online();if(now!=lastOnline){Arrays.fill(compare,null);lastOnline=now;drag=-1;eqGesture=false;}
        m=a.session.state();
        if(screen==0&&m!=null){for(int i=0;i<7;i++){
            double v=State.volume(m,i);put(mixValues[i],i<3?Integer.toString((int)v):db(v));Scene.Node cap=root.byId(mixCaps[i]);
            if(cap!=null){float center=i<3?331-(float)v/84*200:198-(float)v*(v>=0?67f/24f:67f/37.5f);shift(mixCaps[i],center-cap.h/2-cap.ay());}
        }}
        if(screen==1&&m!=null){
            put("197:6397",State.EQ_COUNTS[eqSection]+"-BAND EQUALIZER · "+State.EQ_NAMES[eqSection]);
            put("197:6398",online()?"K500 RESPONSE":"PRESET RESPONSE");
            int t=State.type(m,eqSection,band);put("197:6482","BAND "+(band+1)+" · "+(t==16?"LOW SHELF":t==32?"HIGH SHELF":"BELL"));
            put("197:6485",hz(State.hz(m,eqSection,band)));put("197:6488",db(State.gain(m,eqSection,band)/10.0));put("197:6491",String.format(Locale.US,"%.2f",State.q(m,eqSection,band)/10.0));
            for(int j=0;j<7;j++){
                hidden.add("197:"+(6499+j*4));
            }
            // Native curve / handles replace only Figma preview geometry.
            for(int id=6439;id<=6460;id+=3)hidden.add("197:"+id);
            for(int id=6463;id<=6479;id+=2)hidden.add("197:"+id);
        }
        if(screen==2&&m!=null){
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
            put("198:6430",new String[]{"MAIN · FRONT L/R","SURROUND · REAR L/R","CENTER · VOCAL","SUB · SUBWOOFER"}[zone]);put("198:6434",db(State.volume(m,zone+3)));
            int delay=new int[]{0xd4,0xd8,0xdc,0xde}[zone];put("198:6437",f16(delay)+" ms");put("198:6440",zone<2?f16(delay+2)+" ms":"—");
            int hp=xoField(zone+3,true),lp=xoField(zone+3,false);
            slider("198:6445","198:6447","198:6448",logNorm(f16(hp)),298,hz(f16(hp)));
            slider("198:6450","198:6452","198:6453",logNorm(f16(lp)),298,hz(f16(lp)));
        }
        if(screen==5||screen==8){
            if(a.selected!=null)put(screen==5?"198:6603":"200:6238","Selected · "+a.selectedName);
            if(a.session.connected()){
                put(screen==5?"198:6513":"200:6148","10 hardware slots");
                put(screen==5?"198:6554":"200:6189","Tap a slot to recall");
            }else {put(screen==5?"198:6513":"200:6148","10 local factory previews");put(screen==5?"198:6554":"200:6189","Tap to preview locally");}
        }
        if(screen==6){
            put("198:6648",a.session.connected()?"CONNECTED":a.session.busy()?"CONNECTING":"OFFLINE");
            put("198:6656",a.session.status());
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
            slider("198:6777","198:6779","198:6780",read(5)/41f,350,read(5)==0?"OFF":(read(5)-91)+" dB");
            slider("198:6782","198:6784","198:6785",read(0xdf)/240f,350,db((read(0xdf)-120)/10.0));
            put("198:6787","—");put("198:6792","—");put("198:6797","—");
        }
    }
    @Override public String text(Scene.Node n){
        if(n.t.equals("PREVIEW MODE"))return online()?"LIVE":a.session.busy()?"CONNECTING":"PREVIEW MODE";
        if(n.t.equals("K500 NOT CONNECTED"))return online()?"K500 · BLUETOOTH LE":a.session.busy()?"READING DEVICE":a.session.connected()?"TAP HERE TO SYNC":"LOCAL EDITOR";
        return texts.getOrDefault(n.id,n.t);
    }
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
        drawZone(canvas,Viewport.BOTTOM,Viewport.H,viewport.rail);
        int save=canvas.save();canvas.translate(0,viewport.headEnd);canvas.scale(viewport.sx,viewport.body);canvas.translate(0,-Viewport.TOP);
        scene.renderZone(canvas,root,this,Viewport.TOP,Viewport.BOTTOM,viewport.sx/viewport.body);
        if(screen==1&&m!=null)drawEq(canvas);
        if(m!=null&&screen==7)for(int i=0;i<6;i++)drawHardwareKey(canvas,20+i*85,105,72,36,new String[]{"INPUT 1","INPUT 2","BT","USB DRIVE","OPTICAL","USB AUDIO"}[i],read(6)==i,0xff4ba7ff);
        if(m!=null&&screen==2){drawHardwareKey(canvas,19,167,110,46,"MIC A",mic==0,0xff48e79e);drawHardwareKey(canvas,134,167,110,46,"MIC B",mic==1,0xff48e79e);}
        if(m!=null&&screen==4)for(int i=0;i<4;i++)drawHardwareKey(canvas,176,109+i*72,64,40,"EDIT",zone==i,0xffff9253);
        if((screen==5||screen==8)&&a.session.slot()>0){int i=a.session.slot()-1;float x=18+(i%2)*140,y=109+(i/2)*51;p.setColor(0xff4ed5c7);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);canvas.drawRoundRect(x+1,y+1,x+136,y+46,4,4,p);p.setStyle(Paint.Style.FILL);}
        if(screen==3&&m!=null)drawFx(canvas);
        canvas.restoreToCount(save);
    }
    private void drawZone(Canvas canvas,float from,float to,float sy){
        int save=canvas.save();canvas.translate(0,viewport.y(from));canvas.scale(viewport.sx,sy);canvas.translate(0,-from);
        scene.renderZone(canvas,root,this,from,to,viewport.sx/sy);canvas.restoreToCount(save);
    }
    private void drawHardwareKey(Canvas c,float x,float y,float width,float height,String text,boolean active,int color){
        Bitmap skin=scene.image(active?"ff2d7092e6a5a68a.png":"731dba4a075d2e68.png");if(skin==null)return;
        float w=Math.min(width-2,(height-2)*72/37f),hh=w*37/72f,left=x+(width-w)/2,top=y+(height-hh)/2;
        p.setColor(Color.WHITE);p.setStyle(Paint.Style.FILL);c.drawBitmap(skin,null,new RectF(left,top,left+w,top+hh),p);
        if(active){p.setColor(color);if(android.os.Build.VERSION.SDK_INT>=29)p.setBlendMode(BlendMode.COLOR);c.drawRoundRect(left+w*.035f,top+hh*.045f,left+w*.965f,top+hh*.865f,4,4,p);if(android.os.Build.VERSION.SDK_INT>=29)p.setBlendMode(BlendMode.SRC_OVER);}
        drawText(c,text,x+width/2,y+height/2+2,11,active?Color.WHITE:0xff101b20);
    }
    private void drawFx(Canvas c){
        p.setColor(0xff0c1114);p.setStyle(Paint.Style.FILL);c.drawRect(47,117,439,215,p);c.drawRect(509,117,901,215,p);
        p.setStrokeWidth(1);p.setColor(0xff26353a);for(int i=0;i<8;i++){c.drawLine(47+i*56,117,47+i*56,215,p);c.drawLine(509+i*56,117,509+i*56,215,p);}for(int i=0;i<5;i++){c.drawLine(47,117+i*24,439,117+i*24,p);c.drawLine(509,117+i*24,901,117+i*24,p);}
        Path path=new Path();float gain=file(0x74)/100f,pre=f16(0xca),decay=Math.max(1,f16(0xc8));for(int i=0;i<=100;i++){float ms=i*15f;float amp=ms<pre?0:(float)(gain*Math.exp(-6.9*(ms-pre)/decay));float x=47+i*3.92f,y=214-93*amp;if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}
        p.setStyle(Paint.Style.STROKE);p.setColor(0xffd79af9);p.setStrokeWidth(1.8f);c.drawPath(path,p);
        int repeats=file(0x7c),delay=f16(0xcc);p.setColor(0xff79e4f4);for(int i=0;i<=repeats;i++){float pos=509+i*delay*392/1000f;if(pos>901)break;float amp=(float)(file(0x7b)/100.0*Math.pow(.7,i));c.drawLine(pos,214,pos,214-amp*93,p);}p.setStyle(Paint.Style.FILL);
    }
    private static float logNorm(int hz){return (float)(Math.log(Math.max(20,hz)/20.0)/Math.log(1000));}
    private static int fromLog(float t){return (int)Math.round(20*Math.pow(1000,Math.max(0,Math.min(1,t))));}
    private float eqX(int b){return 42+655*logNorm(State.hz(m,eqSection,b));}
    private float eqY(int b){return 205.5f-State.gain(m,eqSection,b)/10f*231/48;}
    private void drawEq(Canvas c){
        int count=State.EQ_COUNTS[eqSection];
        // Exact biquad response at 48 kHz for each native PEQ band. Device internal sample rate not yet identified.
        double[][] coefficients=new double[count][];for(int b=0;b<count;b++)coefficients[b]=biquad(State.hz(m,eqSection,b),State.q(m,eqSection,b)/10.0,State.gain(m,eqSection,b)/10.0,State.type(m,eqSection,b));
        float[] total=new float[161];int save=c.save();c.clipRect(42,90,697,321);
        Path path=new Path();for(int b=0;b<count;b++){path.reset();for(int i=0;i<=160;i++){
            double f=20*Math.pow(1000,i/160.0);float value=(float)response(coefficients[b],f);total[i]+=value;float x=42+655*i/160f,y=205.5f-value*231/48;if(i==0)path.moveTo(x,y);else path.lineTo(x,y);
        }p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.4f);p.setColor(colors[b]);c.drawPath(path,p);}
        path.reset();for(int i=0;i<=160;i++){float x=42+655*i/160f,y=205.5f-total[i]*231/48;if(i==0)path.moveTo(x,y);else path.lineTo(x,y);}
        p.setColor(0xff83f6f4);p.setStrokeWidth(2.5f);c.drawPath(path,p);c.restoreToCount(save);
        for(int b=0;b<count;b++){float x=eqX(b),y=eqY(b);p.setStyle(Paint.Style.FILL);p.setColor(0xff102126);c.drawCircle(x,y,13,p);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(b==band?2.5f:1.5f);p.setColor(colors[b]);c.drawCircle(x,y,13,p);p.setStyle(Paint.Style.FILL);drawText(c,""+(b+1),x,y+4,11,colors[b]);
            float w=714f/count,left=8+b*w;p.setColor(b==band?0xff22373d:0xff10181b);c.drawRoundRect(left,358,left+w-4,398,4,4,p);
            p.setColor(colors[b]);c.drawRect(left,358,left+w-4,359,p);drawText(c,"B"+(b+1)+" "+hz(State.hz(m,eqSection,b)),left+(w-4)/2,371,10,colors[b]);drawText(c,db(State.gain(m,eqSection,b)/10.0),left+(w-4)/2,389,10,0xffdce4e6);
        }
    }
    private void drawText(Canvas c,String t,float x,float y,float size,int color){p.setStyle(Paint.Style.FILL);p.setColor(color);p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);int save=c.save();c.scale(1,viewport.sx/viewport.body,x,y);c.drawText(t,x,y,p);c.restoreToCount(save);}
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
    private void eq(int b,int hz,int q,int gain,boolean end){int s=eqSection;edit("eq"+s+":"+b,z->State.setEq(z,s,b,hz,q,gain),end);}
    private int xoField(int s,boolean hp){if(s<2)return hp?0x98:0x9a;if(s==2)return hp?0x9c:0x9e;return 0xa0+(s-3)*8+(hp?0:4);}
    private int xoType(int s,boolean hp){if(s<2)return hp?0x13:0x14;if(s==2)return hp?7:8;return new int[]{0x2c,0x40,0x54,0x68}[s-3]+(hp?0:2);}
    private int xoSelector(int s,boolean hp){int base=s<2?0:s==2?2:new int[]{4,8,12,14}[s-3];return base+(hp?0:1);}
    private void crossover(int s,boolean hp,int freq,int type,boolean end){
        if(type<0||type>7){if(end)a.message("Filter type is not known from readback");return;}
        edit("xo"+s+hp,b->{int tail=s<2?u(b[0x16]):s==2?u(b[0x1b]):0;State.putFile16(b,xoField(s,hp),freq);b[xoType(s,hp)]=(byte)type;return frame(0x11,xoSelector(s,hp),type,freq&255,freq>>8,tail);},end);
    }
    private void crossoverDialog(int s){

        if(s>=7){fxDetails(s==7?0:1);return;}
        new AlertDialog.Builder(a).setTitle("Crossover · "+State.EQ_NAMES[s]).setItems(new String[]{"High-pass frequency","Low-pass frequency","High-pass filter","Low-pass filter"},(d,i)->{
            boolean hp=i%2==0;
            if(i<2)a.valueDialog(hp?"HPF · Hz":"LPF · Hz",f16(xoField(s,hp)),20,20000,v->crossover(s,hp,v,read(xoType(s,hp)),true));
            else new AlertDialog.Builder(a).setTitle("Filter type").setItems(new String[]{"Bypass","Bessel 12","Butterworth 12","Bessel 18","Butterworth 18","Bessel 24","Butterworth 24","Linkwitz-Riley 24"},(x,t)->crossover(s,hp,f16(xoField(s,hp)),t,true)).show();
        }).show();
    }
    private void compareEq(){
        if(m==null){need();return;}
        int s=eqSection;byte[] previous=compare[s];int off=State.EQ_OFF[s],n=State.EQ_COUNTS[s]*5;
        compare[s]=Arrays.copyOfRange(m,off,off+n);
        if(previous==null){a.message("A captured · adjust EQ, then tap A/B to compare");return;}
        for(int i=0;i<State.EQ_COUNTS[s];i++){final int b=i,p=i*5;edit("eq"+s+":"+b,mem->{int hz=u16(previous,p),q=u(previous[p+2]),t=u(previous[p+3])&0x30,g=((u(previous[p+3])&128)!=0?-1:1)*u(previous[p+4]);int dst=State.eqOffset(s,b);System.arraycopy(previous,p,mem,dst,5);return Protocol.eq(State.EQ_IDS[s],b,hz,q,t,g);},i==State.EQ_COUNTS[s]-1);}
        a.message("A/B switched");
    }
    private void eqPage(int s){eqSection=s;band=0;page(1);}
    private void micComp(){

        String[] options={"Threshold · dB","Ratio","Attack · ms","Release · 0.1 s"};
        int[] offsets={0xf,0x10,0x11,0x12},mins={-50,1,1,1},maxs={0,100,100,50};
        new AlertDialog.Builder(a).setTitle("MIC Compressor").setItems(options,(d,i)->a.valueDialog(options[i],read(offsets[i])-(i==0?50:0),mins[i],maxs[i],v->edit("mic",b->{b[offsets[i]]=(byte)(v+(i==0?50:0));return State.mic(b);},true))).show();
    }
    private void outputDetail(int kind){
        int z=zone,base=State.outputBase(z);
        if(kind==0){eqPage(z+3);return;}if(kind==3){crossoverDialog(z+3);return;}
        String[] labels=kind==1?new String[]{"Threshold · dB","Ratio","Attack · ms","Release · 0.1 s"}:new String[]{"Mic Direct","Music","Reverb","Echo"};
        int[] offsets=kind==1?new int[]{12,13,14,15}:new int[]{4,6,8,10};
        int[] lo=kind==1?new int[]{-50,1,1,1}:new int[]{0,0,0,0},hi=kind==1?new int[]{0,100,100,50}:new int[]{100,100,100,100};
        new AlertDialog.Builder(a).setTitle(State.EQ_NAMES[z+3]+(kind==1?" compressor":" routing")).setItems(labels,(d,i)->a.valueDialog(labels[i],file(base+offsets[i])-(kind==1&&i==0?50:0),lo[i],hi[i],v->edit("output"+z,b->{State.put(b,base+offsets[i],v+(kind==1&&i==0?50:0));return State.output(b,z);},true))).show();
    }
    private void anti(){a.valueDialog("Anti-feedback level",read(0x1b),0,4,v->edit("mic",b->{b[0x1b]=(byte)(int)v;return State.mic(b);},true));}
    private void delay(int side){int z=zone;if(z>=2&&side==1)return;int f=new int[]{0xd4,0xd8,0xdc,0xde}[z]+side*2;
        a.valueDialog("Delay · ms",f16(f),0,50,v->edit("output"+z,b->{State.putFile16(b,f,v);return State.output(b,z);},true));}
    private void fxDetails(int type){
        boolean rev=type==0;String[] labels=rev?new String[]{"HPF · Hz","LPF · Hz"}:new String[]{"HPF · Hz","LPF · Hz","Direct","Left pre-delay · ms","Right pre-delay · %","Equalizer"};
        new AlertDialog.Builder(a).setTitle(rev?"Reverb":"Echo").setItems(labels,(d,i)->{
            if(i==5){eqPage(8);return;}int f=rev?(i==0?0xc0:0xc2):new int[]{0xc4,0xc6,0x80,0xce,0x82}[i];boolean scalar=i==2||i==4;
            int min=i==0?20:i==1?4000:i==4?-50:0,max=i==0?1000:i==1?16000:i==4?50:100;
            a.valueDialog(labels[i],scalar?file(f)-(i==4?50:0):f16(f),min,max,v->edit(rev?"reverb":"echo",b->{if(scalar)State.put(b,f,v+(i==4?50:0));else State.putFile16(b,f,v);return rev?State.reverb(b):State.echo(b);},true));
        }).show();
    }
    private void fxSlider(int i,float t,boolean end){
        int[] fields={0x74,0x76,0xc8,0xca,0x7b,0x7c,0xcc,0x81},lo={0,0,500,0,0,0,0,0},hi={100,100,5000,100,100,10,1000,100};
        int v=Math.round(lo[i]+Math.max(0,Math.min(1,t))*(hi[i]-lo[i]));boolean rev=i<4;int f=fields[i];
        edit(rev?"reverb":"echo",b->{if(i==2||i==3||i==6)State.putFile16(b,f,v);else State.put(b,f,v);return rev?State.reverb(b):State.echo(b);},end);
    }
    private boolean inside(float x,float y,float l,float t,float r,float b){return x>=l&&x<=r&&y>=t&&y<=b;}
    private void tap(float x,float y){
        if(y<52&&x>=745&&a.session.connected()&&!online()){a.session.returnLive();return;}
        if(y<52&&x>=150&&x<745){int tab=(int)((x-150)/85);if(tab==1){eqSection=2;band=1;}page(tab);return;}
        if(screen==0){
            int i=(int)((x-8)/131);if(i<0||i>6)return;
            if(x<8+i*131+70&&y>=100&&y<=240){int button=(int)((y-109)/43);if(i==0){if(button==1)eqPage(2);else page(7);}
                else if(i==1){if(button>=2)anti();else{mic=button;page(2);}}
                else if(i==2)page(3);else{zone=i-3;if(button==0)eqPage(i);else if(button==1){page(4);outputDetail(i==6?3:1);}else{page(4);delay(0);}}}
            return;
        }
        if(screen==1){
            if(y>=358&&x<722&&m!=null){band=clamp((int)((x-8)/(714f/State.EQ_COUNTS[eqSection])),0,State.EQ_COUNTS[eqSection]-1);invalidate();return;}
            if(y>=358&&x>=727&&x<823){crossoverDialog(eqSection);return;}
            if(y>=358&&x>=827&&x<924){compareEq();return;}
            if(inside(x,y,728,257,820,301)){if(m!=null)eq(band,State.hz(m,eqSection,band),State.q(m,eqSection,band),0,true);else need();return;}
            if(inside(x,y,823,257,915,301)){int s=eqSection;edit("bypass",b->State.bypass(b,s),true);return;}
            if(x>=728&&x<=920&&y>=100&&y<=245&&m!=null){
                int b=band;if(y<142)a.valueDialog("Frequency · Hz",State.hz(m,eqSection,b),20,20000,v->eq(b,v,State.q(m,eqSection,b),State.gain(m,eqSection,b),true));
                else if(y<198)a.valueDialog("Gain · 0.1 dB",State.gain(m,eqSection,b),-240,240,v->eq(b,State.hz(m,eqSection,b),State.q(m,eqSection,b),v,true));
                else a.valueDialog("Q · ×10",State.q(m,eqSection,b),1,250,v->eq(b,State.hz(m,eqSection,b),v,State.gain(m,eqSection,b),true));return;
            }
        }
        if(screen==2){if(y>=167&&y<=214&&x<260){mic=x<130?0:1;invalidate();return;}if(y>=222&&y<=264&&x<260){if(x>=130)anti();else edit("miclink",b->{boolean v=u(b[State.fileOff(0x92)])==0;State.put(b,0x92,v?1:0);return v?frame(0x3c,1,1,0x9e):frame(0x3c,0,0,0xc4);},true);return;}
            if(x>=280&&y>=98&&y<358){if(y<220){if(x<594)eqPage(mic);else micComp();}else {if(x<594)crossoverDialog(mic);else anti();}return;}
            if(inside(x,y,20,96,246,160))a.valueDialog("Mic Volume",read(1),0,read(0xb),v->volume(1,v,true));
        }
        if(screen==3&&y>=338&&y<388){if(x<315)fxDetails(0);else if(x<462)eqPage(7);else fxDetails(1);return;}
        if(screen==4){
            if(x<260&&y>=99&&y<385){zone=clamp((int)((y-99)/72),0,3);invalidate();return;}
            if(y>=259&&y<375&&x>=280){outputDetail(y<318?(x<592?0:1):(x<592?2:3));return;}
            if(y>=97&&y<166&&x>=282&&x<440){a.valueDialog("Output level · 0.5 dB",(int)(State.volume(m,zone+3)*2),-75,48,v->volume(zone+3,v/2.0,true));return;}
            if(y>=97&&y<166&&x>=450&&x<770){delay(x<610?0:1);return;}
            if(y>=103&&y<156&&x>=785)a.message("Output EQ link is not a verified K500 command");
        }
        if(screen==5||screen==8){
            if(x<307&&y>=109&&y<361){int slot=1+2*(int)((y-109)/51)+(x>=158?1:0);if(slot<=10)a.recallSlot(slot);return;}
            if(y>=89&&y<132&&x>=325){if(x<439){page(5);return;}if(x<555){a.importFile();return;}if(x<671){a.chooseOfficial(1,51);return;}if(x<787){a.chooseOfficial(11,40);return;}a.importFile();return;}
            if(y>=136&&y<328&&x>=327){if(screen==5){int row=clamp((int)((y-136)/32),0,5);if(row==0){page(8);return;}int[] lo={1,11,21,31,41,42},hi={10,20,30,40,41,51};a.chooseOfficial(lo[row],hi[row]);return;}
                int idx=2*clamp((int)((y-135)/38),0,4)+(x>=620?1:0);if(idx<a.official.length)a.selectOfficial(a.official[idx]);return;}
            if(y>=351&&y<=394&&x>=327){if(x<510)a.previewSelected();else if(x<707)a.saveFile();else a.sendFile();return;}
        }
        if(screen==6){
            if(y>=173&&y<223&&x<447){if(x<225)a.find();else a.disconnect();return;}
            if(x>=465&&y>=97&&y<355){
                int row=(int)((y-97)/43);
                if(row==0)a.valueDialog("Music start volume",read(3),0,84,v->edit("music",b->{b[3]=(byte)(int)v;return State.music(b);},true));
                else if(row==1)edit("adj",b->{boolean on=u(b[0x8c])==0;b[0x8c]=(byte)(on?1:0);return frame(7,on?1:0,3);},true);
                else if(row>=4&&row<=5){int off=row==4?0x8e:0x8d;a.valueDialog("Record level",read(off)+1,1,6,v->edit("record"+row,b->{b[off]=(byte)(v-1);return row==4?frame(0x3e,3,v-1,0x54):frame(0x3e,v-1,0,0);},true));}
                else a.message("Bluetooth name editing requires device-specific confirmation");return;
            }
        }
        if(screen==7){
            if(y>=105&&y<=141&&x<520){int i=clamp((int)((x-20)/85),0,5);edit("music",b->{b[6]=(byte)i;return State.music(b);},true);return;}
            if(y>=98&&y<144&&x>550){int dir=x<650?-1:x>825?1:0;if(dir!=0)edit("music",b->{b[9]=(byte)clamp(u(b[9])+dir,0,14);return State.music(b);},true);return;}
            if(x>550&&y>=247)a.message("This tone parameter is read-only until verified command mapping is available");
        }
    }
    private int identifyDrag(float x,float y){
        if(screen==0&&y>=102&&y<=356){int i=(int)((x-8)/131);if(i>=0&&i<7&&x>=8+i*131+70&&x<=8+i*131+106)return i;}
        if(screen==1&&m!=null&&inside(x,y,40,90,699,321)){int nearest=0;float dist=Float.MAX_VALUE;for(int i=0;i<State.EQ_COUNTS[eqSection];i++){float d=(eqX(i)-x)*(eqX(i)-x)+(eqY(i)-y)*(eqY(i)-y);if(d<dist){dist=d;nearest=i;}}band=nearest;return 50;}
        if(screen==2&&x>=20&&x<=246){if(y>=293&&y<=321)return 20;if(y>=340&&y<=367)return 21;}
        if(screen==3&&y>=260&&y<=333){int i=x<462?0:4;float xx=x<462?x:x-462;if(xx>=242)i++;else if(xx<20)return -1;if(y>=300)i+=2;return 30+i;}
        if(screen==4&&y>=196&&y<=223&&x>=282&&x<=908)return x<600?40:41;
        if(screen==7){if(y>=188&&y<=322&&x>=34&&x<=510){int i=clamp((int)((x-20)/85),0,5);return 60+i;}if(x>=559&&x<=909&&y>=174&&y<=194)return 70;if(x>=559&&x<=909&&y>=219&&y<=242)return 71;}
        return -1;
    }
    private void drag(float x,float y,boolean end){
        if(drag>=0&&drag<7){double v=drag<3?(331-y)/200*84:y<198?(198-y)/67*24:-(y-198)/67*37.5;volume(drag,drag<3?Math.max(0,Math.min(84,v)):Math.max(-37.5,Math.min(24,v)),end);return;}
        if(drag==50&&m!=null){
            int f=fromLog((x-42)/655f),g=clamp(Math.round((205.5f-y)/231*480),-240,240);int q=State.q(m,eqSection,band);eq(band,f,q,g,end);return;
        }
        if(drag==20||drag==21){int n=clamp(Math.round((x-20)/224*84),0,84),off=drag==20?0xb:0xa;edit("mic",b->{b[off]=(byte)n;if(off==0xb)b[1]=(byte)Math.min(u(b[1]),n);return State.mic(b);},end);return;}
        if(drag>=30&&drag<38){int i=drag-30;float l=(i>=4?462:0)+(i%2==0?21:242);fxSlider(i,(x-l)/204,end);return;}
        if(drag==40||drag==41){boolean hp=drag==40;int s=zone+3,f=fromLog((x-(hp?283:608))/298);if(m!=null)crossover(s,hp,f,read(xoType(s,hp)),end);else if(end)need();return;}
        if(drag>=60&&drag<66){int i=Math.min(drag-60,4),v=clamp(Math.round((313-y)/118*24),0,24);edit("music",b->{b[0x16+i]=(byte)v;return State.music(b);},end);return;}
        if(drag==70){int v=clamp(Math.round((x-559)/350*41),0,41);edit("music",b->{b[5]=(byte)v;return State.music(b);},end);}
        if(drag==71){int v=clamp(Math.round((x-559)/350*240),0,240);edit("bass",b->{b[0xdf]=(byte)v;return frame(0x0c,2,0,v&255,v>>8,9);},end);}
    }
    @Override public boolean onTouchEvent(android.view.MotionEvent e){
        m=a.session.state();float x=viewport.inverseX(e.getX()),y=viewport.inverseY(e.getY());int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_DOWN){gestureGeneration=a.session.editorGeneration();downX=lastX=x;downY=lastY=y;drag=identifyDrag(x,y);eqGesture=false;pinch0=0;return true;}
        if(gestureGeneration!=a.session.editorGeneration()){drag=-1;eqGesture=false;return true;}
        if(action==MotionEvent.ACTION_POINTER_DOWN&&drag==50&&e.getPointerCount()>=2&&m!=null){pinch0=distance(e);q0=State.q(m,eqSection,band);eqGesture=true;return true;}
        if(action==MotionEvent.ACTION_MOVE){
            if(drag==50&&e.getPointerCount()>=2&&pinch0>0&&m!=null){int q=clamp(Math.round(q0*distance(e)/pinch0),1,250);eq(band,State.hz(m,eqSection,band),q,State.gain(m,eqSection,band),false);}
            else if(drag>=0&&!eqGesture){lastX=x;lastY=y;drag(x,y,false);}return true;
        }
        if(action==MotionEvent.ACTION_UP){if(drag>=0){if(eqGesture&&m!=null)eq(band,State.hz(m,eqSection,band),State.q(m,eqSection,band),State.gain(m,eqSection,band),true);else drag(x,y,true);}else if(Math.hypot(x-downX,y-downY)<20)tap(x,y);drag=-1;performClick();return true;}
        if(action==MotionEvent.ACTION_CANCEL){drag=-1;return true;}return true;
    }
    private float distance(MotionEvent e){return (float)Math.hypot(e.getX(0)-e.getX(1),e.getY(0)-e.getY(1));}
    @Override public boolean performClick(){super.performClick();return true;}
}
