package com.nexus.download;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;

/** Writes a compatible ID3v2.3 title and front-cover APIC before the MPEG audio. */
final class Mp3Artwork {
    private Mp3Artwork(){}
    static void embed(File mp3,String title,byte[] jpeg)throws IOException{
        if(jpeg==null||jpeg.length<4||jpeg.length>1048576||(jpeg[0]&255)!=255||(jpeg[1]&255)!=216)throw new IOException("JPEG inválido");
        ByteArrayOutputStream tagBytes=new ByteArrayOutputStream();
        DataOutputStream tag=new DataOutputStream(tagBytes);
        if(title!=null&&!title.isEmpty()){
            ByteArrayOutputStream t=new ByteArrayOutputStream();
            t.write(1);t.write(title.getBytes(StandardCharsets.UTF_16));frame(tag,"TIT2",t.toByteArray());
        }
        ByteArrayOutputStream pic=new ByteArrayOutputStream();
        pic.write(0);pic.write("image/jpeg".getBytes(StandardCharsets.US_ASCII));pic.write(0);pic.write(3);pic.write(0);pic.write(jpeg);
        frame(tag,"APIC",pic.toByteArray());tag.flush();
        byte[] payload=tagBytes.toByteArray();
        File temp=File.createTempFile("artwork-",".tmp",mp3.getParentFile());
        try{
            try(RandomAccessFile in=new RandomAccessFile(mp3,"r");
                DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new FileOutputStream(temp)))){
                long start=audioStart(in);if(start>=in.length())throw new IOException("MP3 sem áudio");
                out.write(new byte[]{'I','D','3',3,0,0});
                int n=payload.length;out.writeByte((n>>>21)&127);out.writeByte((n>>>14)&127);out.writeByte((n>>>7)&127);out.writeByte(n&127);out.write(payload);
                in.seek(start);byte[] buf=new byte[65536];int count;while((count=in.read(buf))!=-1)out.write(buf,0,count);
            }
            Files.move(temp.toPath(),mp3.toPath(),StandardCopyOption.REPLACE_EXISTING);
        }finally{if(temp.exists())temp.delete();}
    }
    private static void frame(DataOutputStream out,String id,byte[] data)throws IOException{
        out.write(id.getBytes(StandardCharsets.US_ASCII));out.writeInt(data.length);out.writeShort(0);out.write(data);
    }
    private static long audioStart(RandomAccessFile in)throws IOException{
        if(in.length()<10)return 0;
        byte[] h=new byte[10];in.readFully(h);
        if(h[0]!='I'||h[1]!='D'||h[2]!='3')return 0;
        if(h[3]<2||h[3]>4)throw new IOException("ID3 não reconhecido");
        long size=0;for(int i=6;i<10;i++){if((h[i]&128)!=0)throw new IOException("ID3 inválido");size=(size<<7)|(h[i]&127);}
        long end=10+size+((h[3]==4&&(h[5]&16)!=0)?10:0);
        if(end>in.length())throw new IOException("ID3 incompleto");return end;
    }
}
