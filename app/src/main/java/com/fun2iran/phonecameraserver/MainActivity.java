package com.fun2iran.phonecameraserver;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.hardware.camera2.*;
import android.media.Image;
import android.media.ImageReader;
import android.util.Size;
import java.io.*;
import java.net.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    private static final int PORT=8080;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader reader;
    private Handler handler;
    private HandlerThreadCompat cameraThread;
    private ServerSocket server;
    private volatile boolean running=false;
    private volatile byte[] latest=null;
    private volatile String facing="back";
    private TextView status;
    private CameraManager manager;

    @Override public void onCreate(Bundle b){ super.onCreate(b); handler=new Handler(Looper.getMainLooper()); manager=(CameraManager)getSystemService(CAMERA_SERVICE); buildUi(); if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.CAMERA},10); }
    private void buildUi(){ LinearLayout box=new LinearLayout(this); box.setOrientation(1); box.setPadding(28,40,28,24); box.setGravity(Gravity.CENTER_HORIZONTAL); TextView title=new TextView(this); title.setText("Phone Camera Server"); title.setTextSize(24); box.addView(title); status=new TextView(this); status.setText("Hotspot را روشن کنید و لپ‌تاپ را به آن وصل کنید."); status.setTextSize(16); status.setPadding(0,30,0,20); box.addView(status); Button start=new Button(this); start.setText("Start camera server"); box.addView(start); start.setOnClickListener(v->{ if(!running) startServer(); }); Button stop=new Button(this); stop.setText("Stop"); box.addView(stop); stop.setOnClickListener(v->stopServer()); setContentView(box); }
    private void startServer(){ try{ server=new ServerSocket(); server.setReuseAddress(true); server.bind(new InetSocketAddress(PORT)); running=true; new Thread(()->{ while(running){ try{ Socket s=server.accept(); new Thread(()->handle(s)).start(); }catch(Exception e){ if(running) e.printStackTrace(); } } }).start(); String ip=findHotspotIp(); status.setText("Server active\nhttp://"+ip+":"+PORT+"\nKeep this app open."); openCamera(); }catch(Exception e){ status.setText("Server error: "+e.getMessage()); stopServer(); } }
    private String findHotspotIp(){ try{ Enumeration<NetworkInterface> n=NetworkInterface.getNetworkInterfaces(); while(n.hasMoreElements()){ NetworkInterface ni=n.nextElement(); Enumeration<InetAddress> a=ni.getInetAddresses(); while(a.hasMoreElements()){ InetAddress x=a.nextElement(); String ip=x.getHostAddress(); if(!x.isLoopbackAddress() && ip.matches("192\\.168\\.\\d+\\.1")) return ip; } } }catch(Exception ignored){} try{ Enumeration<NetworkInterface> n=NetworkInterface.getNetworkInterfaces(); while(n.hasMoreElements()){ Enumeration<InetAddress>a=n.nextElement().getInetAddresses(); while(a.hasMoreElements()){InetAddress x=a.nextElement();if(!x.isLoopbackAddress() && x instanceof Inet4Address)return x.getHostAddress();}}}catch(Exception ignored){} return "PHONE_IP"; }
    private void handle(Socket s){ try{ s.setSoTimeout(30000); BufferedReader in=new BufferedReader(new InputStreamReader(s.getInputStream())); String line=in.readLine(); if(line==null){s.close();return;} String path=line.split(" ")[1]; while((line=in.readLine())!=null&&!line.isEmpty()){} OutputStream out=s.getOutputStream(); if(path.startsWith("/switch")){ facing=path.contains("front")?"front":"back"; closeCamera(); openCamera(); byte[] body="OK".getBytes(); out.write(("HTTP/1.1 200 OK\r\nContent-Length: 2\r\nAccess-Control-Allow-Origin: *\r\n\r\n").getBytes());out.write(body); } else if(path.startsWith("/stream")){ out.write(("HTTP/1.1 200 OK\r\nContent-Type: multipart/x-mixed-replace; boundary=frame\r\nCache-Control: no-cache\r\nConnection: close\r\nAccess-Control-Allow-Origin: *\r\n\r\n").getBytes()); while(running&&!s.isClosed()){ byte[] frame=latest; if(frame!=null){ out.write(("--frame\r\nContent-Type: image/jpeg\r\nContent-Length: "+frame.length+"\r\n\r\n").getBytes()); out.write(frame); out.write("\r\n".getBytes()); out.flush(); } Thread.sleep(100); } } else { String html="<!doctype html><html><meta name='viewport' content='width=device-width,initial-scale=1'><title>Phone Camera</title><body style='background:#111;color:white;text-align:center;font:16px Arial'><h2>Phone Camera</h2><button onclick=\"fetch('/switch?camera=back')\">Back</button> <button onclick=\"fetch('/switch?camera=front')\">Front</button><p><img style='width:100%;max-width:900px' src='/stream'></p></body></html>"; byte[] body=html.getBytes("UTF-8"); out.write(("HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: "+body.length+"\r\nConnection: close\r\n\r\n").getBytes());out.write(body); } out.flush(); }catch(Exception ignored){}finally{try{s.close();}catch(Exception ignored){}} }
    private void openCamera(){ try{ String chosen=null; for(String id:manager.getCameraIdList()){ CameraCharacteristics c=manager.getCameraCharacteristics(id); Integer f=c.get(CameraCharacteristics.LENS_FACING); if((f==CameraCharacteristics.LENS_FACING_FRONT&&facing.equals("front"))||(f==CameraCharacteristics.LENS_FACING_BACK&&facing.equals("back"))){chosen=id;break;} } if(chosen==null)return; String id=chosen; if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return; Size size=new Size(640,480); reader=ImageReader.newInstance(size.getWidth(),size.getHeight(),android.graphics.ImageFormat.JPEG,2); reader.setOnImageAvailableListener(r->{ Image image=r.acquireLatestImage(); if(image!=null){try{ByteBuffer buf=image.getPlanes()[0].getBuffer();byte[] data=new byte[buf.remaining()];buf.get(data);latest=data;}finally{image.close();}}},handler); manager.openCamera(id,new CameraDevice.StateCallback(){public void onOpened(CameraDevice c){camera=c;try{c.createCaptureSession(Collections.singletonList(reader.getSurface()),new CameraCaptureSession.StateCallback(){public void onConfigured(CameraCaptureSession cs){session=cs;try{CaptureRequest.Builder req=c.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);req.addTarget(reader.getSurface());req.set(CaptureRequest.JPEG_QUALITY,(byte)65);req.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,new android.util.Range<>(10,10));cs.setRepeatingRequest(req.build(),null,handler);}catch(Exception e){}}public void onConfigureFailed(CameraCaptureSession cs){}},handler);}catch(Exception e){} }public void onDisconnected(CameraDevice c){c.close();}public void onError(CameraDevice c,int e){c.close();}},handler); }catch(Exception e){} }
    private void closeCamera(){try{if(session!=null){session.stopRepeating();session.close();session=null;}}catch(Exception ignored){}try{if(camera!=null){camera.close();camera=null;}}catch(Exception ignored){}try{if(reader!=null){reader.close();reader=null;}}catch(Exception ignored){}latest=null;}
    private void stopServer(){running=false;closeCamera();try{if(server!=null)server.close();}catch(Exception ignored){}status.setText("Server stopped");}
    @Override protected void onDestroy(){stopServer();super.onDestroy();}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==10&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)status.setText("Permission granted. Turn on hotspot and start server.");}
    static class HandlerThreadCompat{}
}
