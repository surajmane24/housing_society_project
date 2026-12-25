import java.io.*; import java.net.*; import java.nio.file.*; import java.util.*; import java.util.concurrent.*; import java.util.concurrent.atomic.*; import java.util.regex.*;
/** Load of T-23. args: api mailpit seconds mobile1,mobile2 */
public class Load {
  static String api, mail; static volatile boolean stop; static long t0;
  static final Map<String,AtomicLong> count=new ConcurrentSkipListMap<>();
  static void hit(String k){ count.computeIfAbsent(k,x->new AtomicLong()).incrementAndGet(); }
  record R(int code,String body){}
  static R call(String m,String url,String token,String type,byte[] body) throws IOException {
    HttpURLConnection c=(HttpURLConnection)URI.create(url).toURL().openConnection(); c.setRequestMethod(m); c.setConnectTimeout(20000); c.setReadTimeout(90000);
    if(token!=null) c.setRequestProperty("Authorization","Bearer "+token);
    if(body!=null){ c.setRequestProperty("Content-Type",type); c.setDoOutput(true); c.setFixedLengthStreamingMode(body.length); try(OutputStream o=c.getOutputStream()){o.write(body);} }
    int code=c.getResponseCode(); InputStream in=code>=400?c.getErrorStream():c.getInputStream(); String s=in==null?"":new String(in.readAllBytes(),"UTF-8"); if(in!=null) in.close(); return new R(code,s); }
  static String find(String re,String s){ Matcher m=Pattern.compile(re).matcher(s); return m.find()?m.group(1):null; }
  static class User { final String mobile; volatile String access, refresh; User(String m){mobile=m;}
    void login() throws Exception { R o=call("POST",api+"/api/v1/auth/otp",null,"application/json",("{\"mobile\":\""+mobile+"\"}").getBytes());
      String id=find("\"codeRequestId\":\"([^\"]+)\"",o.body); if(id==null) throw new IllegalStateException("otp "+o);
      String code=null; for(int i=0;i<40&&code==null;i++){ Thread.sleep(300); code=find("\"Snippet\":\"[^\"]*?\\b(\\d{6})\\b",call("GET",mail+"/api/v1/search?query=to:"+mobile.replace("+","")+"@otp.hsp.local",null,null,null).body); }
      R l=call("POST",api+"/api/v1/auth/login",null,"application/json",("{\"codeRequestId\":\""+id+"\",\"mobile\":\""+mobile+"\",\"code\":\""+code+"\",\"client\":\"MOBILE\"}").getBytes()); take(l); }
    void take(R l){ String a=find("\"accessToken\":\"([^\"]+)\"",l.body), r=find("\"refreshToken\":\"([^\"]+)\"",l.body); if(a==null||r==null) throw new IllegalStateException("login "+l.code); access=a; refresh=r; }
    void renew() throws Exception { take(call("POST",api+"/api/v1/auth/refresh",null,"application/json",("{\"refreshToken\":\""+refresh+"\"}").getBytes())); } }
  public static void main(String[] a) throws Exception {
    System.setProperty("http.maxConnections","400"); api=a[0]; mail=a[1]; int secs=Integer.parseInt(a[2]); List<User> users=new ArrayList<>(); for(String m:a[3].split(",")){ User u=new User(m); u.login(); users.add(u);} 
    // 20 uploads: 4 x 50 MP 4:2:0, 4 x 25 MP 4:4:4 (both at the budget), 11 ordinary phone photos, 1 with 50 scans
    String[] mix="budget420 phone1 budget444 phone2 phone3 phone1 budget420 phone2 budget444 phone3 scans50 phone1 budget420 phone2 budget444 phone3 phone1 budget420 budget444 phone2".split(" ");
    Map<String,byte[]> pic=new HashMap<>(); for(String m:mix) pic.put(m,multipart(Files.readAllBytes(Path.of("pics",m+".jpg"))));
    String[] gets={"/api/v1/me","/api/v1/notices","/api/v1/all-notices","/api/v1/expenses","/actuator/health","/api/v1/me/notifications"};
    // 200 readers: 10 seconds of every minute without a pause, else one request every 1 to 2.5 seconds each
    t0=System.currentTimeMillis(); System.out.println("START "+t0/1000); List<Thread> ts=new ArrayList<>();
    for(int k=0;k<6;k++){ int me=k; ts.add(new Thread(()->{ int i=me*3; while(!stop){ int at=i++; String p=mix[at%mix.length]; String ad=(at/mix.length+at+me)%2==0?"expense":"notice"; try{ R r=call("POST",api+"/api/v1/"+ad+"-files",users.get(me%users.size()).access,"multipart/form-data; boundary=XhspX",pic.get(p)); String why=find("\"reason\":\"([^\"]+)\"",r.body); hit("UP "+p+"_"+ad+" "+r.code+(why==null?"":" "+why)); }catch(Exception e){ hit("UP "+p+"_"+ad+" "+e.getClass().getSimpleName()); nap(200);} } })); }
    for(int k=0;k<200;k++){ int me=k; ts.add(new Thread(()->{ int i=me; while(!stop){ String g=gets[i++%gets.length]; try{ R r=call("GET",api+g,users.get(me%users.size()).access,null,null); hit("GET "+r.code); }catch(Exception e){ hit("GET "+e.getClass().getSimpleName()); nap(200);} long at=System.currentTimeMillis()-t0; if(at%60_000>10_000) nap(1000+ThreadLocalRandom.current().nextInt(1500)); } })); }
    ts.forEach(t->{t.setDaemon(true);t.start();}); long renew=t0+300_000, line=t0+30_000;
    while(!Files.exists(Path.of("STOP")) && (System.currentTimeMillis()-t0<secs*1000L || a.length>4 && accepted()<Long.parseLong(a[4]) && System.currentTimeMillis()-t0<3*secs*1000L)){ Thread.sleep(1000); long now=System.currentTimeMillis();
      if(now>renew){ renew=now+300_000; for(User u:users) try{u.renew();}catch(Exception e){ System.out.println("RENEW failed "+e); } }
      if(now>line){ line=now+30_000; System.out.println((now-t0)/1000+"s "+count); 
        long ce=count.entrySet().stream().filter(e->e.getKey().contains("Exception")).mapToLong(e->e.getValue().get()).sum(); if(ce>5000){ System.out.println("server gone"); break; } } }
    stop=true; Thread.sleep(8000); long ok=0; for(var e:count.entrySet()) if(e.getKey().startsWith("UP")&&e.getKey().endsWith("201")) ok+=e.getValue().get();
    System.out.println("END "+System.currentTimeMillis()/1000+" accepted pictures "+ok); count.forEach((k,v)->System.out.println("  "+k+" = "+v)); System.exit(0);
  }
  static long accepted(){ return count.entrySet().stream().filter(e->e.getKey().startsWith("UP")&&e.getKey().endsWith("201")).mapToLong(e->e.getValue().get()).sum(); }
  static void nap(long ms){ try{Thread.sleep(ms);}catch(InterruptedException e){} }
  static byte[] multipart(byte[] f) throws IOException { ByteArrayOutputStream o=new ByteArrayOutputStream(); o.write("--XhspX\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".getBytes()); o.write(f); o.write("\r\n--XhspX--\r\n".getBytes()); return o.toByteArray(); }
}
