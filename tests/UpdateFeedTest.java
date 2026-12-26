package com.dongwon.sleeptimeline;

import java.io.*;
import java.nio.file.*;
import java.util.Arrays;
import java.nio.charset.StandardCharsets;

public class UpdateFeedTest {
    static final String HASH="ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    static final String MANIFEST="versionCode=3130\nversionName=3.13.0\nbytes=3\nsha256="+HASH+"\n";
    static final String PKG="com.dongwon.sleeptimeline";
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static InputStream stream(String s){return new ByteArrayInputStream(s.getBytes(StandardCharsets.US_ASCII));}
    public static void main(String[] args)throws Exception{
        UpdateFeed feed=new UpdateFeed(stream(MANIFEST));
        check(feed.accepts(3120,PKG,PKG,3130,"3.13.0",true));
        check(!feed.accepts(3130,PKG,PKG,3130,"3.13.0",true));
        check(!feed.accepts(3140,PKG,PKG,3130,"3.13.0",true));
        check(!feed.accepts(3120,PKG,PKG,3130,"3.13.0",false));
        check(!feed.accepts(3120,PKG,"org.example.other",3130,"3.13.0",true));
        check(!feed.accepts(3120,PKG,PKG,3121,"3.13.0",true));
        check(!feed.accepts(3120,PKG,PKG,3130,"3.13.1",true));
        check(feed.filename().equals("dayreport-3130.apk"));
        for(String bad:Arrays.asList("",MANIFEST.replace(HASH,"unknown"),MANIFEST.replace("bytes=3","bytes=40000000"),
                MANIFEST.replace("3130","-1"),MANIFEST.replace("3.13.0","../foo"),MANIFEST+new String(new char[5000]))){
            try{new UpdateFeed(stream(bad));throw new AssertionError();}catch(IOException expected){}
        }
        File dir=Files.createTempDirectory("dayreport-test-").toFile(),f=new File(dir,"update.apk");
        try{
            feed.save(stream("abc"),f);check(feed.matches(f));
            for(String bad:Arrays.asList("ab","xyz","abcd")){
                try{feed.save(stream(bad),f);throw new AssertionError();}catch(IOException expected){}
                check(feed.matches(f)&&dir.list().length==1);
            }
            Files.write(f.toPath(),new byte[]{1,2,3});check(!feed.matches(f));
        }finally{f.delete();dir.delete();}
        if(args.length==1){
            File folder=new File(args[0]);
            try(InputStream in=new FileInputStream(new File(folder,"latest.properties"))){
                UpdateFeed live=new UpdateFeed(in);
                check(live.matches(new File(folder,live.filename())));
                System.out.println("PASS: release "+live.version+" matches feed and checksum");
            }
        }
        System.out.println("PASS: version, package, signer policy, malformed feed, partial, corrupt and oversize downloads");
    }
}
