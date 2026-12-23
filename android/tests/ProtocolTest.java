package com.sonkupik.k500;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import static com.sonkupik.k500.Protocol.*;

public final class ProtocolTest {
    static void check(boolean b,String message){if(!b)throw new AssertionError(message);}
    static byte[] hex(String s){String[] a=s.trim().split(" +");byte[] b=new byte[a.length];for(int i=0;i<a.length;i++)b[i]=(byte)Integer.parseInt(a[i],16);return b;}
    static void expect(byte[] b,String expected){check(Arrays.equals(b,hex(expected)),expected+" actual "+hex(b));}
    static String hex(byte[] b){StringBuilder x=new StringBuilder();for(byte v:b)x.append(String.format("%02x",u(v)));return x.toString();}
    static byte[] response(int cmd,byte[] data){byte[] b=new byte[data.length+5];b[0]=0x55;put16(b,1,data.length+1);b[3]=(byte)cmd;System.arraycopy(data,0,b,4,data.length);int sum=0;for(int i=1;i<b.length-1;i++)sum+=u(b[i]);b[b.length-1]=(byte)-sum;return b;}
    public static void main(String[] args)throws Exception{
        expect(heartbeat(),"AA 01 1C E3");expect(handshake(),"AA 01 3F C0");
        expect(read(0,58),"AA 06 40 00 00 3A 00 63 1D");
        expect(read(928,11),"AA 06 40 A0 03 0B 00 63 A9");
        expect(bleRead(0,52),"AA 05 40 00 00 34 00 87");
        expect(bleRead(936,3),"AA 05 40 A8 03 03 00 0D");
        expect(bleRecall(1),"AA 02 01 00 FD");
        expect(blePacket(heartbeat(),0,65),"AA 01 1C E3 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00");
        expect(blePacket(handshake(),0,20),"AA 01 3F C0 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00");
        check(blePacket(frame(new byte[25]),0,65).length==40,"native forty byte packet");
        for(int mtu:new int[]{20,39,40,65,514}){
            byte[] packet=frame(new byte[69]);int off=0;
            while(off<packet.length){int n=bleChunkLength(packet.length-off,mtu);byte[] wire=blePacket(packet,off,mtu);
                check((wire.length==20||wire.length==40)&&wire.length<=mtu,"BLE fixed packet size");
                check(Arrays.equals(Arrays.copyOf(wire,n),Arrays.copyOfRange(packet,off,off+n)),"BLE chunk keeps every native byte");
                for(int t=n;t<wire.length;t++)check(wire[t]==0,"BLE trailing pad");off+=n;}
        }
        byte[] identity=hex("00 17 01 02 05 00 5A 80 01 00 F5 01 00 00 00 08 0D AB 03 CE 00 00");
        check(bleIdentity(identity),"donor K500 identity");identity[4]=6;check(!bleIdentity(identity),"foreign product");
        byte[] memory=new byte[MEMORY];memory[0]=1;check(memoryChecksum(memory,(byte)-1),"correct donor checksum");check(!memoryChecksum(memory,(byte)1),"bad checksum");
        check(namedK500("KTV_BLE_0123")&&namedK500("K500")&&!namedK500("KTV_BT_0123")&&!namedK500("Headset"),"one-tap scan names");
        expect(eq(2,2,355,10,0,-111),"AA 09 03 02 02 63 01 0A 80 6F 60 33");
        expect(eq(0,2,355,10,0,-111),"AA 09 03 00 02 63 01 0A 80 6F 00 95");
        expect(eq(8,2,355,10,0,-111),"AA 09 03 08 02 63 01 0A 80 6F 00 8D");
        expect(recall(1),"AA 03 01 00 03 F9");expect(recallHandshake(),"AA 03 3F 00 03 BB");
        byte[] z=new byte[SLOT];expect(storeBegin(z),"AA 08 41 90 02 00 00 00 00 00 25");
        expect(storeCommit(z,1),"AA 07 43 00 00 38 00 00 00 7E");
        byte[] first=storeChunk(z,0),last=storeChunk(z,600);check(first.length==72&&u(first[first.length-1])==0x3d,"first store chunk");check(last.length==68&&u(last[last.length-1])==0xeb,"last store chunk");
        byte[] data=new byte[58];new Random(19).nextBytes(data);byte[] r=response(0xbf,data);
        for(int k=1;k<r.length;k++){Parser p=new Parser();check(p.feed(Arrays.copyOf(r,k)).isEmpty(),"partial "+k);List<Reply> got=p.feed(Arrays.copyOfRange(r,k,r.length));check(got.size()==1&&Arrays.equals(got.get(0).data,data),"split "+k);}
        Parser parser=new Parser();byte[] corrupt=response(0xe3,new byte[]{5});corrupt[corrupt.length-1]^=1;
        check(parser.feed(corrupt).isEmpty(),"corrupt ignored");check(parser.feed(r).size()==1,"resync");
        byte[] m=new byte[MEMORY];m[4]=84;m[0xb]=84;m[3]=25;m[9]=7;m[0x16]=9;m[0x17]=9;m[0x18]=9;m[0x19]=8;m[0x1a]=8;m[6]=2;m[5]=21;expect(State.setVolume(m,0,25),"AA 0C 02 19 19 54 02 09 09 09 08 08 07 15 23");
        // Manufacturer Android 3.20 DoTx(2): gate is the last payload byte.
        byte[] beforeGate=m.clone();
        expect(State.setGate(m,0),"AA 0C 02 19 19 54 02 09 09 09 08 08 07 00 38");
        expect(State.setGate(m,1),"AA 0C 02 19 19 54 02 09 09 09 08 08 07 01 37");
        expect(State.setGate(m,41),"AA 0C 02 19 19 54 02 09 09 09 08 08 07 29 0F");
        beforeGate[5]=41;check(Arrays.equals(beforeGate,m),"gate changes only offset 5");
        expect(State.setBass(m,120),"AA 06 0C 02 00 78 00 09 6B");
        expect(State.setBass(m,240),"AA 06 0C 02 00 F0 00 09 F3");
        expect(State.setBass(m,0),"AA 06 0C 02 00 00 00 09 E3");
        for(int row=0;row<5;row++){
            int min=row==3?80:0,max=row==0?41:row==3?8000:240;
            check(State.toneAt(row,0)==min&&State.toneAt(row,1)==max,"tone endpoints "+row);
            for(int v=min;v<=max;v+=row==3?10:1)check(State.toneAt(row,State.tonePosition(row,v))==v,"tone slider inverse "+row+" "+v);
        }
        for(float[] size:new float[][]{{932,430},{1600,900},{2400,1080},{1280,800},{1920,1080},{1024,768}}){
            Viewport v=new Viewport(size[0],size[1]);
            check(Math.abs(v.y(430)-size[1])<.001&&v.y(0)==0,"viewport covers full height");
            check(Math.abs(v.inverseX(size[0])-932)<.001,"viewport covers full width");
            for(int y=0;y<=430;y++)check(Math.abs(v.inverseY(v.y(y))-y)<.001,"viewport touch inverse "+y);
            check(v.body>0&&v.rail>0,"positive viewport segments");
            for(int strip=0;strip<7;strip++){
                double lo=strip<3?0:-37.5,hi=strip<3?84:12;
                float start=v.y(131),end=v.y(331),half=27*v.unit;
                for(double value=lo;value<=hi;value+=.5){
                    float thumb=v.y(GraphMath.faderY(strip,value));
                    float fill=GraphMath.slotStart(thumb,start,end);
                    check(fill>=thumb-.001&&fill<=end+.001,"light only below cap");
                    check(thumb-half>=start-half-.001&&thumb+half<=end+half+.001,"pocket contains cap at every value");
                }
                check(GraphMath.slotStart(end,start,end)==end,"minimum no fill");
            }
        }
        for(int i=0;i<7;i++){double lo=i<3?0:-37.5,hi=i<3?84:12;check(Math.abs(GraphMath.faderY(i,lo)-331)<.01,"full lower travel");check(Math.abs(GraphMath.faderY(i,hi)-131)<.01,"full upper travel");
            for(double val=lo;val<=hi;val+=.5)check(Math.abs(GraphMath.faderValue(i,GraphMath.faderY(i,val))-val)<.001,"fader inverse");}
        for(int i=3;i<7;i++){
            byte[] gainMem=new byte[MEMORY]; int off=State.VOLUME_OFF[i];
            gainMem[off]=75;gainMem[off+2]=98;
            byte[] packet=State.setVolume(gainMem,i,24);
            check(State.volume(gainMem,i)==12&&u(packet[4])==99,"native +12 output ceiling "+i);
            check(u(gainMem[off+2])==(i<5?99:98),"stereo sibling limited, mono untouched");
            packet=State.setVolume(gainMem,i,-100);
            check(State.volume(gainMem,i)==-37.5&&u(packet[4])==0,"native lower endpoint");
        }
        int[] idx={0,0,0,1,1,1,1,2,2},mask={96,96,128,1,4,16,64,1,2};
        for(int i=0;i<9;i++){
            byte[] mem=new byte[MEMORY];mem[0x27d]=(byte)0xfd;mem[0x27e]=(byte)0xff;mem[0x27f]=3;
            byte[] original=mem.clone();
            check(!State.eqBypassed(mem,i),"initial active "+i);
            byte[] packet=State.bypass(mem,i);
            check(State.eqBypassed(mem,i),"bypass active "+i);
            check(u(packet[4+idx[i]])==(u(original[0x27d+idx[i]])&~mask[i]),"native active-low mask");
            State.bypass(mem,i);check(!State.eqBypassed(mem,i)&&Arrays.equals(original,mem),"toggle restores exact shared bits");
        }
        check(Math.abs(GraphMath.delayMetres(50)-17.15)<.0001,"50 ms equivalent path");
        check(GraphMath.delayMetres(0)==0,"zero delay path");
        check(Math.abs(GraphMath.crossover(2,true,1000,1000)+3.0103)<.001,"BW12 cutoff");
        check(Math.abs(GraphMath.crossover(7,false,1000,1000)+6.0206)<.001,"LR24 cutoff");
        check(GraphMath.crossover(0,true,1000,20)==0,"bypass flat");
        check(GraphMath.compressor(-30,-20,4)==-30&&GraphMath.compressor(0,-20,4)==-15,"compressor response");
        if(args.length>0){
            String[] names;try(java.util.stream.Stream<Path> files=Files.list(Paths.get(args[0]))){names=files.map(p->p.getFileName().toString()).toArray(String[]::new);}
            String[] mobile=PresetCatalog.ordered(names);
            check(mobile.length==50,"Android count");
            for(int i=0;i<mobile.length;i++){
                String f=mobile[i];check(PresetCatalog.displayNumber(f)==i+1&&PresetCatalog.bank(f)==i/10,"contiguous bank and display index");
                check(PresetCatalog.canonicalNumber(f)==(i<40?i+1:i+2),"filename canonical identity");
                check(PresetCatalog.usb(f)==(Files.readAllBytes(Paths.get(args[0],f))[14]==5),"source filter");
            }
            check(mobile[40].equals("42_KONSER_NYANYI.k500")&&mobile[49].equals("51_REGGAE_DUB.k500"),"legacy mobile display maps to original file IDs");
            check(PresetCatalog.displayNumber("41_GOLDEN_D2R.k500")==0&&Arrays.asList(names).contains("41_GOLDEN_D2R.k500"),"only mobile excludes desktop GOLDEN");
        }
        if(args.length>0){try(java.util.stream.Stream<Path> paths=Files.list(Paths.get(args[0]))){
            for(Path f:(Iterable<Path>)paths.sorted()::iterator)if(f.toString().endsWith(".k500")){
                byte[] b=Files.readAllBytes(f);byte[] image=State.slot(b);
                Workspace w=new Workspace();w.preview(b);
                check(!w.synced()&&Arrays.equals(b,w.exportPreview()),"editable initial preview round trip");
                w.edit(zm->State.setVolume(zm,2,46));check(State.volume(w.state(),2)==46,"offline fader");
                w.edit(zm->State.setEq(zm,2,0,750,15,-24));check(State.hz(w.state(),2,0)==750&&State.gain(w.state(),2,0)==-24,"offline EQ");
                byte[] toneBefore=w.state().clone();
                check(w.editLocal(zm->State.setLocalTone(zm,2,80)),"local mid");
                check(w.editLocal(zm->State.setLocalTone(zm,3,2300)),"local mid frequency");
                check(w.editLocal(zm->State.setLocalTone(zm,4,175)),"local treble");
                check(State.toneRaw(w.state(),2)==80&&State.toneRaw(w.state(),3)==2300&&State.toneRaw(w.state(),4)==175,"tone readback");
                put16(toneBefore,0xe1,80);put16(toneBefore,0xe3,2300);put16(toneBefore,0xe5,175);
                check(Arrays.equals(toneBefore,w.state()),"only intended native fields change");
                byte[] edited=w.exportPreview();check(Arrays.equals(State.slot(edited),Arrays.copyOf(w.state(),SLOT)),"edited preset round trip");
                byte[] local=w.state();w.detach();check(w.state()==local&&!w.synced(),"connecting retains editor");
                w.edit(zm->State.setVolume(zm,2,58));check(State.volume(w.state(),2)==58,"editing during connect");
                w.adopt(State.preview(b));check(w.synced()&&Arrays.equals(w.state(),State.preview(b)),"device wins, no offline replay");
                byte[] live=w.state().clone();
                check(!w.editLocal(zm->State.setLocalTone(zm,2,180))&&Arrays.equals(live,w.state()),"unverified live WRITE forbidden");
                w.edit(zm->State.setVolume(zm,2,60));check(State.volume(w.state(),2)==60,"live edit");
                w.detach();check(!w.synced()&&State.volume(w.state(),2)==60,"disconnect retains last local state");
                w.edit(zm->State.setVolume(zm,2,12));check(State.volume(w.state(),2)==12,"editing after disconnect");
                check(w.exportPreview()==null,"device snapshot cannot masquerade as donor file");
                System.out.println(f.getFileName()+" "+hex(MessageDigest.getInstance("SHA-256").digest(image)));
                byte[] copy=b.clone();copy[0]^=1;try{State.slot(copy);throw new AssertionError("corrupt donor accepted");}catch(IllegalArgumentException expected){}
            }
        }}
        for(int selected=0;selected<4;selected++)for(int zMode=0;zMode<4;zMode++){
            check(OutputProfile.showCurve(false,selected,zMode)==(selected==zMode),"KTV draws selected curve only");
            check(OutputProfile.showCurve(true,selected,zMode),"DLMS draws all four curves");
            check(OutputProfile.rowZone(false,zMode)==zMode&&OutputProfile.rowZone(true,zMode)==3-zMode,"mode maps display rows to physical IDs");
        }
        check(!OutputProfile.showPresetMenu(false)&&OutputProfile.showPresetMenu(true),"preset dropdown exclusive to DLMS");
        for(int color:OutputProfile.COLORS){
            check((OutputProfile.strokeColor(color,true)>>>24)==255,"active crossover opaque");
            check((OutputProfile.strokeColor(color,false)>>>24)==76,"other crossover stroke transparent");
        }
        check(OutputProfile.ACTIVE_FILL_ALPHA>OutputProfile.INACTIVE_FILL_ALPHA,"active fill emphasized");
        // A 4-way set of independent LR24 bandpasses is not a phase-compensated
        // LR crossover tree. Regression exposes (never hides) the nominal dip.
        CrossoverSafety safety=new CrossoverSafety();
        if(args.length>1){
            int[][] edges={{35,90,250,2500},{40,100,300,3000},{45,110,350,4000}};
            for(int i=0;i<OutputProfile.PRESETS.length;i++){
                byte[] donor=Files.readAllBytes(Paths.get(args[1],OutputProfile.PRESETS[i]));
                byte[] mPro=State.preview(donor);check(OutputProfile.pro(mPro),"PRO native name");
                CrossoverSafety.Report estimate=safety.analyze(mPro);
                check(estimate.matched&&estimate.lr24,"PRO adjacent LR24 electrical edge match");
                check(estimate.dipDb<-5&&estimate.dipDb>-11,"multi-way nominal phase dip must be disclosed");
                check(estimate.peakDb<0.5,"PRO electrical nominal peak check");
                check(estimate.notable()&&estimate.message().contains("NOT CALIBRATED"),"never label template speaker safe");
                check(safety.analyze(mPro)==estimate,"summation cache reuses immutable result");
                OutputProfile.Curves curves=new OutputProfile.Curves();
                for(int zoneIdx=0;zoneIdx<4;zoneIdx++){
                    int h=edges[i][3-zoneIdx],l=zoneIdx==0?20000:edges[i][4-zoneIdx];
                    check(State.file16(mPro,OutputProfile.cutoffField(zoneIdx,true))==h&&State.file16(mPro,OutputProfile.cutoffField(zoneIdx,false))==l,"four-way matched edges");
                    check(OutputProfile.rowZone(mPro,zoneIdx)==3-zoneIdx&&State.volume(mPro,zoneIdx+3)==-15,"physical mapping and starting gain");
                    float[] curve=curves.get(mPro,zoneIdx);float[] before=curve.clone();
                    check(curve==curves.get(mPro,zoneIdx)&&Arrays.equals(before,curve),"cached response");
                    check(u(mPro[OutputProfile.typeOffset(zoneIdx,true)])==7&&u(mPro[OutputProfile.typeOffset(zoneIdx,false)])==7,"LR24 active types");
                    State.putFile16(mPro,OutputProfile.cutoffField(zoneIdx,true),h+1);
                    check(curve==curves.get(mPro,zoneIdx)&&!Arrays.equals(before,curve),"response invalidation");
                    check(safety.analyze(mPro)!=estimate,"summation invalidates on filter movement");
                }
                byte[] linked=State.preview(donor);
                check(OutputProfile.linkEdge(linked,1,true,edges[i][2]+20),"adjacent preview link");
                check(State.file16(linked,OutputProfile.cutoffField(1,true))==State.file16(linked,OutputProfile.cutoffField(2,false)),"linked edge exact");
                check(!OutputProfile.linkEdge(linked,0,false,19000),"outer edge independent");
                byte[] edited=State.exportPreview(donor,mPro);
                int[] sections={3,5,7,9};
                for(int zoneIdx=0;zoneIdx<4;zoneIdx++){int section=sections[zoneIdx],foot=State.fileEq[section]+2+State.count[section]*8;
                    check(u16(edited,foot+10)==State.file16(mPro,OutputProfile.cutoffField(zoneIdx,true)),"desktop primary HP footer mirrors editor");}
                check(Arrays.equals(State.slot(edited),Arrays.copyOf(mPro,SLOT)),"PRO round trip after edit");
            }
            System.err.println("3 PRO presets: physical mapping, all LR24 edges, cached graph, edited native/desktop round trip passed");
        }
        System.err.println("Golden command, packet fragmentation, checksum and slot tests passed");
    }
}
