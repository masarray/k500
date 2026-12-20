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
        byte[] m=new byte[MEMORY];m[4]=84;m[0xb]=84;m[3]=25;m[9]=7;m[0x16]=9;m[0x17]=9;m[0x18]=9;m[0x19]=8;m[0x1a]=8;m[6]=2;m[5]=21;expect(State.setVolume(m,0,25),"AA 0D 02 19 19 54 02 09 09 09 08 08 07 15 00 22");
        if(args.length>0){try(java.util.stream.Stream<Path> paths=Files.list(Paths.get(args[0]))){
            for(Path f:(Iterable<Path>)paths.sorted()::iterator)if(f.toString().endsWith(".k500")){
                byte[] b=Files.readAllBytes(f);byte[] image=State.slot(b);
                System.out.println(f.getFileName()+" "+hex(MessageDigest.getInstance("SHA-256").digest(image)));
                byte[] copy=b.clone();copy[0]^=1;try{State.slot(copy);throw new AssertionError("corrupt donor accepted");}catch(IllegalArgumentException expected){}
            }
        }}
        System.err.println("Golden command, packet fragmentation, checksum and slot tests passed");
    }
}
