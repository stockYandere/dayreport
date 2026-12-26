package com.dongwon.sleeptimeline;

import java.io.*;
import java.net.URL;
import java.security.MessageDigest;
import java.util.Properties;
import javax.net.ssl.HttpsURLConnection;

/** Fixed public channel, no device identifiers, tokens or local records in requests. */
final class UpdateFeed {
    static final String ROOT="https://raw.githubusercontent.com/stockYandere/dayreport/ccr-9f75daea-5kn4k2/updates/";
    static final int MAX_APK=32*1024*1024;
    final int code,bytes;
    final String version,digest;

    UpdateFeed(InputStream source)throws IOException{
        ByteArrayOutputStream data=new ByteArrayOutputStream();
        copy(source,data,4096);
        Properties p=new Properties();
        p.load(new ByteArrayInputStream(data.toByteArray()));
        try{
            code=Integer.parseInt(p.getProperty("versionCode",""));
            bytes=Integer.parseInt(p.getProperty("bytes",""));
        }catch(NumberFormatException e){throw new IOException("Invalid update numbers",e);}
        version=p.getProperty("versionName","");
        digest=p.getProperty("sha256","");
        if(code<=0||bytes<=0||bytes>MAX_APK||!version.matches("[0-9]+[.][0-9]+[.][0-9]+")||
                !digest.matches("[a-f0-9]{64}"))throw new IOException("Invalid update metadata");
    }

    String filename(){return "dayreport-"+code+".apk";}

    private static int copy(InputStream in,OutputStream out,int limit)throws IOException{
        byte[] buffer=new byte[16384];
        int n,total=0;
        while((n=in.read(buffer))!=-1){
            if(n>limit-total)throw new IOException("Download exceeds expected size");
            out.write(buffer,0,n);
            total+=n;
        }
        return total;
    }

    private static HttpsURLConnection connect(String file)throws IOException{
        HttpsURLConnection conn=(HttpsURLConnection)new URL(ROOT+file).openConnection();
        conn.setInstanceFollowRedirects(false);
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(15000);
        conn.setUseCaches(false);
        conn.setRequestProperty("User-Agent","dayreport-update");
        conn.setRequestProperty("Accept-Encoding","identity");
        return conn;
    }

    static UpdateFeed latest()throws IOException{
        HttpsURLConnection conn=connect("latest.properties");
        try{
            if(conn.getResponseCode()!=200)throw new IOException("Update information unavailable");
            try(InputStream in=conn.getInputStream()){return new UpdateFeed(in);}
        }finally{conn.disconnect();}
    }

    boolean matches(File f)throws Exception{
        if(!f.isFile()||f.length()!=bytes)return false;
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){
            byte[] buf=new byte[16384];
            int n;
            while((n=in.read(buf))!=-1)md.update(buf,0,n);
        }
        StringBuilder hex=new StringBuilder();
        for(byte b:md.digest())hex.append(Integer.toHexString(256+(b&255)).substring(1));
        return digest.equals(hex.toString());
    }

    void save(InputStream input,File target)throws Exception{
        File temp=File.createTempFile("update-", ".part",target.getParentFile());
        try{
            try(OutputStream out=new FileOutputStream(temp)){
                if(copy(input,out,bytes)!=bytes)throw new IOException("Incomplete update");
            }
            if(!matches(temp))throw new IOException("Invalid file digest");
            if(!temp.renameTo(target))throw new IOException("Cannot save update");
        }finally{if(temp.exists())temp.delete();}
    }

    void download(File target)throws Exception{
        if(matches(target))return;
        HttpsURLConnection conn=connect(filename());
        try{
            if(conn.getResponseCode()!=200)throw new IOException("Update download unavailable");
            try(InputStream in=conn.getInputStream()){save(in,target);}
        }finally{conn.disconnect();}
    }

    boolean accepts(long installed,String expectedPackage,String apkPackage,long apkCode,
                    String apkVersion,boolean sameSigner){
        return code>installed&&code==apkCode&&version.equals(apkVersion)&&
            expectedPackage.equals(apkPackage)&&sameSigner;
    }
}
