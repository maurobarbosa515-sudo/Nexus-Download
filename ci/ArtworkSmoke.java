package com.nexus.download;
import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
public class ArtworkSmoke {
    public static void main(String[] args)throws Exception{
        File f=File.createTempFile("nexus-test-",".mp3");
        try{
            byte[] audio={(byte)255,(byte)251,1,2,3,4,5,6,7,8,9};
            byte[] jpeg={(byte)255,(byte)216,1,2,(byte)255,(byte)217};
            Files.write(f.toPath(),audio);
            Mp3Artwork.embed(f,"Teste",jpeg);
            byte[] first=Files.readAllBytes(f.toPath());
            if(first[0]!='I'||first[3]!=3||!new String(first,java.nio.charset.StandardCharsets.ISO_8859_1).contains("APIC")||!Arrays.equals(audio,Arrays.copyOfRange(first,first.length-audio.length,first.length)))throw new AssertionError("ID3 output");
            Mp3Artwork.embed(f,"Novo",jpeg);
            byte[] second=Files.readAllBytes(f.toPath());
            int n=0;for(int i=6;i<10;i++)n=(n<<7)|(second[i]&127);
            if(second.length!=10+n+audio.length||!Arrays.equals(audio,Arrays.copyOfRange(second,second.length-audio.length,second.length)))throw new AssertionError("Replacement");
            System.out.println("ID3v2.3 APIC smoke test passed");
        }finally{f.delete();}
    }
}
