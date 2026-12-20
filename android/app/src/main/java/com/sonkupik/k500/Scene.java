package com.sonkupik.k500;

import android.content.Context;
import android.graphics.*;
import android.os.Build;
import org.json.*;
import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Native Canvas implementation of the nine editable Figma frames, not a screenshot. */
final class Scene {
    static final String[] IDS={"197:6116","197:6366","198:6115","198:6230","198:6368","198:6480","198:6613","198:6682","200:6115"};
    static final int W=932,H=430;
    
    static final Pattern STOP=Pattern.compile("(rgba?\\([^)]*\\)|#[a-fA-F0-9]{3,8})\\s*([0-9.]+)%");
    static final Pattern URL=Pattern.compile("url\\(\"([^\"]+)\"\\)");
    static final Pattern RGB=Pattern.compile("rgba?\\(([^)]+)\\)");
    final Map<String,Bitmap> images=new HashMap<>();
    final Map<String,Node> pages=new HashMap<>();
    private final Context ctx;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final Typeface[] fonts=new Typeface[4];
    Scene(Context c)throws Exception{
        ctx=c;
        try{Typeface base=Typeface.createFromAsset(ctx.getAssets(),"PlusJakartaSans.ttf");int[] weights={500,600,700,800};for(int i=0;i<4;i++)fonts[i]=Build.VERSION.SDK_INT>=28?Typeface.create(base,weights[i],false):base;}
        catch(RuntimeException ex){for(int i=0;i<4;i++)fonts[i]=Typeface.create("sans-serif",i>=2?Typeface.BOLD:Typeface.NORMAL);}
        for(String id:IDS){String name="scenes/"+id.replace(':','_')+".json";try(InputStream in=ctx.getAssets().open(name)){pages.put(id,new Node(new JSONObject(new String(read(in),java.nio.charset.StandardCharsets.UTF_8)),null));}}
    }
    static byte[] read(InputStream in)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;while((n=in.read(buf))!=-1)b.write(buf,0,n);return b.toByteArray();}
    static String token(String c,String prefix){Matcher m=Pattern.compile("(?:^| )"+Pattern.quote(prefix)+"-\\[([^]]+)\\]").matcher(c);return m.find()?m.group(1):"";}
    static float px(String v,float fallback){try{return Float.parseFloat(v.replace("px",""));}catch(Exception e){return fallback;}}
    static int color(String s,int fallback){
        try{
            if(s.equals("black"))return Color.BLACK;if(s.startsWith("#")){
                String v=s.substring(1);if(v.length()==8)return (int)(Long.parseLong(v.substring(6),16)<<24|Long.parseLong(v.substring(0,6),16));
                if(v.length()==6)return (int)(0xff000000L|Long.parseLong(v,16));
                if(v.length()==3)return Color.parseColor("#"+v.charAt(0)+v.charAt(0)+v.charAt(1)+v.charAt(1)+v.charAt(2)+v.charAt(2));
            }Matcher m=RGB.matcher(s);if(m.find()){String[] x=m.group(1).split(",");return Color.argb(x.length==4?Math.round(Float.parseFloat(x[3].trim())*255):255,Integer.parseInt(x[0].trim()),Integer.parseInt(x[1].trim()),Integer.parseInt(x[2].trim()));}
        }catch(Exception ignored){}return fallback;
    }
    Bitmap image(String name){if(name==null||name.isEmpty())return null;if(images.containsKey(name))return images.get(name);try(InputStream i=ctx.getAssets().open("art/"+name)){Bitmap b=BitmapFactory.decodeStream(i);images.put(name,b);return b;}catch(IOException e){images.put(name,null);return null;}}
    static final class Layer {
        Shader shader;String image;Shader texture;
        Layer(Shader s){shader=s;}Layer(String i){image=i;}
    }
    final class Node {
        final String id,name,c,tag,nav,t,img;
        final float x,y,w,h,r,ts,alpha;final int fg,bg,border,font,align;final boolean clip,contain,blend;
        final List<Node> children=new ArrayList<>();final List<Layer> layers=new ArrayList<>();
        final Node parent;final RectF rect;final Bitmap glow;
        Node cap,rail,pocket;int accent=0xff4ba7ff;
        Node(JSONObject j,Node par)throws JSONException{
            parent=par;id=j.optString("id");name=j.optString("name");c=j.optString("c");tag=j.optString("tag");nav=j.optString("nav");t=j.optString("t");img=j.optString("img");
            x=(float)j.optDouble("x");y=(float)j.optDouble("y");w=(float)j.optDouble("w");h=(float)j.optDouble("h");r=px(token(c,"rounded"),c.contains("rounded-[inherit]")&&par!=null?par.r:0);
            rect=new RectF(0,0,w,h);Matcher sz=Pattern.compile("text-\\[([0-9.]+)px\\]").matcher(c);ts=sz.find()?Float.parseFloat(sz.group(1)):11;
            Matcher fgMatcher=Pattern.compile("text-\\[(#[0-9a-fA-F]+)\\]").matcher(c);fg=fgMatcher.find()?color(fgMatcher.group(1),0xffdce4e6):0xffdce4e6;bg=color(token(c,"bg"),0);border=color(token(c,"border"),0);
            font=c.contains("ExtraBold")?3:c.contains(":Bold")?2:c.contains("SemiBold")?1:0;
            align=c.contains("text-center")?1:c.contains("text-right")?2:0;
            alpha=c.contains("opacity-47")?.47f:c.contains("opacity-45")?.45f:1;
            clip=c.contains("overflow-clip")||c.contains("overflow-hidden");contain=c.contains("object-contain");blend=c.contains("mix-blend-color");
            String bgStr=j.optString("bg");
            if(!bgStr.isEmpty()){
                // Split top-level CSS layers without splitting rgba/gradient commas.
                int dep=0,start=0;List<String> parts=new ArrayList<>();
                for(int i=0;i<bgStr.length();i++){char ch=bgStr.charAt(i);if(ch=='(')dep++;else if(ch==')')dep--;else if(ch==','&&dep==0){parts.add(bgStr.substring(start,i).trim());start=i+1;}}
                parts.add(bgStr.substring(start).trim());
                for(int i=parts.size()-1;i>=0;i--){String part=parts.get(i);Matcher url=URL.matcher(part);
                    if(url.find())layers.add(new Layer(url.group(1)));
                    else if(part.startsWith("linear-gradient")){Matcher stop=STOP.matcher(part);ArrayList<Integer> cols=new ArrayList<>();ArrayList<Float> pos=new ArrayList<>();
                        while(stop.find()){cols.add(color(stop.group(1),0));pos.add(Float.parseFloat(stop.group(2))/100);}
                        if(cols.size()>=2){int[] cs=new int[cols.size()];float[] ps=new float[cols.size()];for(int n=0;n<cs.length;n++){cs[n]=cols.get(n);ps[n]=pos.get(n);}
                            boolean horiz=part.contains("(90deg");layers.add(new Layer(new LinearGradient(0,0,horiz?Math.max(1,w):0,horiz?0:Math.max(1,h),cs,ps,Shader.TileMode.CLAMP)));}
                    }
                }
            } else if(c.contains("bg-gradient-to-b")){
                layers.add(new Layer(new LinearGradient(0,0,0,Math.max(1,h),color(token(c,"from"),0xff172024),color(token(c,"to"),0xff0a1013),Shader.TileMode.CLAMP)));
            }
            Bitmap baked=null;
            Matcher sh=Pattern.compile("shadow-\\[0px_0px_([0-9.]+)px_0px_(#[0-9a-fA-F]{8})").matcher(c);
            if(!name.equals("Value track")&&!name.contains("fader cap")&&sh.find()&&w>0&&h>0&&w<750&&h<400){float radius=Float.parseFloat(sh.group(1));int sc=color(sh.group(2),0);
                baked=Bitmap.createBitmap((int)Math.ceil(w)+20,(int)Math.ceil(h)+20,Bitmap.Config.ARGB_8888);
                Canvas bc=new Canvas(baked);Paint bp=new Paint(Paint.ANTI_ALIAS_FLAG);bp.setColor(sc);bp.setShadowLayer(radius,0,0,sc);bc.drawRoundRect(10,10,10+w,10+h,r,r,bp);
            }
            glow=baked;
            image(img);JSONArray k=j.optJSONArray("k");if(k!=null)for(int i=0;i<k.length();i++)children.add(new Node(k.getJSONObject(i),this));
            for(Node child:children){if(child.name.contains("fader pocket"))pocket=child;else if(child.name.equals("Original machined rail")||child.name.equals("Original rail"))rail=child;else if(child.name.contains("fader cap"))cap=child;}
            if(name.startsWith("MIC strip"))accent=0xff48e79e;else if(name.startsWith("EFFECT strip"))accent=0xffbc76ff;else if(name.startsWith("MAIN strip"))accent=0xffff9b59;else if(name.startsWith("SURROUND strip"))accent=0xff3cdaff;else if(name.startsWith("CENTER strip"))accent=0xffff6596;else if(name.startsWith("SUB strip"))accent=0xfff4d959;
        }
        float ax(){return x+(parent==null?0:parent.ax());}
        float ay(){return y+(parent==null?0:parent.ay());}
        Node byId(String key){if(id.equals(key))return this;for(Node n:children){Node v=n.byId(key);if(v!=null)return v;}return null;}
    }
    interface Overlay {
        String text(Node n);
        boolean hide(Node n);
        float dy(Node n);
        float dx(Node n);
        float width(Node n);
        default int foreground(Node n){return n.fg;}
        default int background(Node n){return n.bg;}
        default int border(Node n){return n.border;}
        default boolean glow(Node n){return true;}
        default float opacity(Node n){return n.alpha;}
    }
    private float textAspect=1,shapeX=1,shapeY=1;
    private final FaderSkin faders=new FaderSkin();
    Typeface editorTypeface(){return fonts[1];}
    void renderBackground(Canvas cv,Node root,Overlay o,Viewport v){
        int save=cv.save();cv.scale(v.sx,v.height/H);renderNode(cv,root,o,false);cv.restoreToCount(save);
    }
    void renderZone(Canvas cv,Node root,Overlay o,float from,float to,float xFactor,float yFactor){
        shapeX=xFactor;shapeY=yFactor;textAspect=yFactor;
        for(Node n:root.children)if(n.y>=from&&n.y<to)renderNode(cv,n,o,true);
        textAspect=shapeX=shapeY=1;
    }
    private void renderNode(Canvas cv,Node n,Overlay o,boolean recurse){
        if(o.hide(n))return;
        int save=cv.save();cv.translate(n.x+o.dx(n),n.y+o.dy(n));
        float width=o.width(n);
        Node owner=n.parent;
        if(owner!=null&&owner.cap!=null&&owner.rail!=null&&owner.pocket!=null){
            Node rail=owner.rail,cap=owner.cap,pocket=owner.pocket;
            if(n==pocket){
                float top=rail.y-pocket.y-cap.h*shapeY/2;
                float bot=rail.y-pocket.y+rail.h+cap.h*shapeY/2;
                faders.pocket(cv,pocket.w,top,bot,shapeX,shapeY);
                cv.restoreToCount(save);return;
            }
            if(n==rail){
                faders.slot(cv,n.w,n.h,cap.y+o.dy(cap)+cap.h/2-rail.y,owner.accent,shapeX);
                cv.restoreToCount(save);return;
            }
        }
        // Entire mechanical assembly shares one uniform physical transform.
        // Do not independently shrink the image while stretching its glow/tint/label.
        boolean atomic=shapeX!=1||shapeY!=1;
        atomic=atomic&&(n.name.startsWith("Hardware key /")||n.name.contains("fader cap")||n.name.equals("Touch slider thumb"));
        float oldX=shapeX,oldY=shapeY,oldText=textAspect;
        if(atomic){cv.scale(shapeX,shapeY,width/2,n.h/2);shapeX=shapeY=textAspect=1;}
        RectF rect=width==n.w?n.rect:new RectF(0,0,width,n.h);
        if(n.name.equals("Value track")&&width<=0){cv.restoreToCount(save);shapeX=oldX;shapeY=oldY;textAspect=oldText;return;}
        if(owner!=null&&n==owner.cap&&owner.rail!=null&&owner.pocket!=null){
            Node rail=owner.rail,pocket=owner.pocket;
            float capCenter=n.y+o.dy(n)+n.h/2;
            float halfWell=pocket.w/2;
            float top=(rail.y-capCenter)/oldY,bot=(rail.y+rail.h-capCenter)/oldY;
            faders.capShadow(cv,n.w,n.h,n.w/2-halfWell,n.h/2+top-n.h/2,n.w/2+halfWell,n.h/2+bot+n.h/2);
        }
        if(n.glow!=null&&o.glow(n)){p.setColor(Color.WHITE);p.setShader(null);cv.drawBitmap(n.glow,-10,-10,p);}
        if(n.clip){if(n.r>0){Path path=new Path();path.addRoundRect(rect,n.r,n.r,Path.Direction.CW);cv.clipPath(path);}else cv.clipRect(rect);}
        float opacity=o.opacity(n);if(opacity<1){cv.saveLayerAlpha(rect,(int)(opacity*255));}
        int background=o.background(n);p.setShader(null);p.setColor(background);
        if(background!=0){
            if(n.blend&&Build.VERSION.SDK_INT>=29)p.setBlendMode(BlendMode.COLOR);
            drawRect(cv,rect,n.name.equals("Value track")?Math.min(n.r,width/2):n.r,p);
            if(n.blend&&Build.VERSION.SDK_INT>=29)p.setBlendMode(BlendMode.SRC_OVER);
        }
        for(Layer l:n.layers){
            if(l.image!=null){Bitmap b=image(l.image);if(b!=null){
                if(l.texture==null){BitmapShader sh=new BitmapShader(b,Shader.TileMode.REPEAT,Shader.TileMode.REPEAT);Matrix m=new Matrix();m.setScale(50f/b.getWidth(),50f/b.getHeight());sh.setLocalMatrix(m);l.texture=sh;}p.setShader(l.texture);p.setColor(Color.WHITE);drawRect(cv,rect,n.r,p);p.setShader(null);
            }}else if(l.shader!=null){p.setColor(Color.WHITE);p.setShader(l.shader);drawRect(cv,rect,n.r,p);p.setShader(null);}
        }
        Bitmap b=image(n.img);if(b!=null){p.setColor(Color.WHITE);RectF dest=rect;
            if(n.contain){float scale=Math.min(width/b.getWidth(),n.h/b.getHeight());float bw=b.getWidth()*scale,bh=b.getHeight()*scale;dest=new RectF((width-bw)/2,(n.h-bh)/2,(width+bw)/2,(n.h+bh)/2);}
            // Hardware artwork on small controls is not stretched with the mixer rack.
            int assetSave=cv.save();
            if(n.h<=65&&width<=220)cv.scale(shapeX,shapeY,width/2,n.h/2);
            cv.drawBitmap(b,null,dest,p);cv.restoreToCount(assetSave);
        }
        int border=o.border(n);if(border!=0){p.setColor(border);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1);drawRect(cv,rect,n.r,p);p.setStyle(Paint.Style.FILL);}
        String t=o.text(n);if(t.equals("Drag to tunePinch to adjust width"))t="Drag to tune\nPinch to adjust width";
        if(t!=null&&!t.isEmpty()){
            p.setColor(o.foreground(n));p.setTypeface(fonts[n.font]);p.setTextSize(n.ts);p.setTextAlign(n.align==1?Paint.Align.CENTER:n.align==2?Paint.Align.RIGHT:Paint.Align.LEFT);
            String[] lines=t.split("\n");int textSave=cv.save();cv.scale(shapeX,textAspect,width/2,n.h/2);float h=p.descent()-p.ascent();float start=(n.h-lines.length*h)/2-p.ascent();float xx=n.align==1?width/2:n.align==2?width:0;
            for(int i=0;i<lines.length;i++){float measured=p.measureText(lines[i]);if(measured>width&&width>0){p.setTextScaleX(width/measured);}cv.drawText(lines[i],xx,start+i*h,p);p.setTextScaleX(1);}
            cv.restoreToCount(textSave);
        }
        if(recurse)for(Node k:n.children)renderNode(cv,k,o,true);
        shapeX=oldX;shapeY=oldY;textAspect=oldText;cv.restoreToCount(save);
    }
    static void drawRect(Canvas c,RectF r,float radius,Paint p){if(radius>0)c.drawRoundRect(r,radius,radius,p);else c.drawRect(r,p);}
}
