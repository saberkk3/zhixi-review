package cn.zhixi.review;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import org.json.JSONObject;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.util.Iterator;
import java.util.concurrent.Executors;
import java.util.concurrent.ExecutorService;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Offline-first progress journal. Network access is limited to a private GitHub repo. */
public final class ProgressSync {
    static final String HOST="https://api.github.com";
    static final long PERIOD=172800000L;
    static final int JOB=12013, MAX=850000;
    static final ExecutorService WORK=Executors.newSingleThreadExecutor();
    private static boolean busy=false;
    private final Context ctx;
    private final SharedPreferences prefs;
    ProgressSync(Context context){ctx=context.getApplicationContext();prefs=ctx.getSharedPreferences("zhixi_sync_v1",Context.MODE_PRIVATE);}
    private static JSONObject obj(JSONObject j,String k){JSONObject v=j.optJSONObject(k);return v==null?new JSONObject():v;}
    static JSONObject empty(){try{return new JSONObject("{\"v\":1,\"baseline\":{},\"events\":{},\"favorites\":{},\"resets\":{}}");}catch(Exception e){throw new IllegalStateException(e);}}
    static JSONObject parse(String raw) throws Exception {if(raw==null||raw.length()>MAX)throw new IOException("同步记录过大");JSONObject j=new JSONObject(raw);if(j.optInt("v")!=1)throw new IOException("不支持的同步版本");for(String k:new String[]{"baseline","events","favorites","resets"})if(j.optJSONObject(k)==null)throw new IOException("同步记录格式不正确");return j;}
    private static int newer(JSONObject a,JSONObject b){int c=Long.compare(a.optLong("t"),b.optLong("t"));return c!=0?c:a.optString("d").compareTo(b.optString("d"));}
    static JSONObject merge(JSONObject a,JSONObject b)throws Exception{
        JSONObject out=empty();for(String k:new String[]{"baseline","events","favorites","resets"}){JSONObject dst=out.getJSONObject(k),left=obj(a,k),right=obj(b,k);for(Iterator<String> it=left.keys();it.hasNext();){String id=it.next();JSONObject x=left.optJSONObject(id);if(x!=null)dst.put(id,x);}for(Iterator<String> it=right.keys();it.hasNext();){String id=it.next();JSONObject x=right.optJSONObject(id),y=dst.optJSONObject(id);if(x==null)continue;boolean take=y==null;if(y!=null){if(k.equals("events"))take=false;else if(k.equals("baseline")){int ca=x.optInt("attempts"),cb=y.optInt("attempts");take=ca>cb||(ca==cb&&(x.optInt("correct")>y.optInt("correct")||(x.optInt("correct")==y.optInt("correct")&&newer(x,y)>0)));}else take=newer(x,y)>0;}if(take)dst.put(id,x);}}
        return out;
    }
    String journal(){synchronized(ProgressSync.class){return prefs.getString("journal",empty().toString());}}
    String putJournal(String raw){synchronized(ProgressSync.class){try{JSONObject incoming=parse(raw);JSONObject old=parse(journal());JSONObject merged=merge(old,incoming);String value=merged.toString();if(value.getBytes(StandardCharsets.UTF_8).length>MAX)throw new IOException("同步记录超过容量，请保留本地备份");if(!value.equals(journal()))prefs.edit().putString("journal",value).putLong("revision",prefs.getLong("revision",0)+1).commit();return value;}catch(Exception ex){prefs.edit().putString("error","保存同步记录失败（本地题库仍保留）："+ex.getMessage()).apply();return "";}}}
    String status(){synchronized(ProgressSync.class){try{return new JSONObject().put("login",prefs.getString("login","")).put("repo",prefs.getString("repo","")).put("auto",prefs.getBoolean("auto",false)).put("busy",busy).put("last",prefs.getLong("last",0)).put("revision",prefs.getLong("revision",0)).put("error",prefs.getString("error","")).toString();}catch(Exception e){return "{}";}}}
    private SecretKey key() throws Exception{KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);String alias="zhixi_github_sync_key_v1";if(!ks.containsAlias(alias)){KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");kg.init(new KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());kg.generateKey();}return (SecretKey)ks.getKey(alias,null);}
    private String encrypt(String token)throws Exception{Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,key());return Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(c.doFinal(token.getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);}
    private String token()throws Exception{String s=prefs.getString("credential","");if(s.isEmpty())throw new IOException("请先登录同步账号");String[] parts=s.split(":",2);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));return new String(c.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8);}
    static class Reply {final int code;final JSONObject body;Reply(int c,JSONObject b){code=c;body=b;}}
    private Reply request(String method,String path,String token,JSONObject payload)throws Exception{
        HttpURLConnection h=(HttpURLConnection)new URL(HOST+path).openConnection();h.setInstanceFollowRedirects(false);h.setConnectTimeout(12000);h.setReadTimeout(20000);h.setRequestMethod(method);h.setRequestProperty("Authorization","Bearer "+token);h.setRequestProperty("Accept","application/vnd.github+json");h.setRequestProperty("User-Agent","Zhixi-Android-Sync");h.setRequestProperty("X-GitHub-Api-Version","2022-11-28");
        try{if(payload!=null){h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json");try(OutputStream o=h.getOutputStream()){o.write(payload.toString().getBytes(StandardCharsets.UTF_8));}}int code=h.getResponseCode();InputStream in=code>=400?h.getErrorStream():h.getInputStream();ByteArrayOutputStream buf=new ByteArrayOutputStream();if(in!=null){try(InputStream stream=in){byte[] b=new byte[8192];int n;while((n=stream.read(b))!=-1){buf.write(b,0,n);if(buf.size()>2500000)throw new IOException("服务器返回记录过大");}}}String data=new String(buf.toByteArray(),StandardCharsets.UTF_8);JSONObject j;try{j=new JSONObject(data);}catch(Exception e){j=new JSONObject();}return new Reply(code,j);}finally{h.disconnect();}
    }
    private static void require(Reply r,int code,String action)throws Exception{if(r.code!=code){if(r.code==401||r.code==403)throw new IOException("认证或仓库权限不足，请检查令牌权限");throw new IOException(action+"失败（HTTP "+r.code+"）");}}
    private boolean claim(){synchronized(ProgressSync.class){if(busy)return false;busy=true;prefs.edit().remove("error").apply();return true;}}
    private void finish(String error){synchronized(ProgressSync.class){busy=false;if(error!=null)prefs.edit().putString("error",error).apply();}}
    void connect(String repository,String credential){if(!claim())return;WORK.execute(()->{String error=null;try{String REPO=repository.trim();if(!REPO.matches("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")||REPO.equalsIgnoreCase("saberkk3/zhixi-review"))throw new IOException("请填写独立的私有同步仓库（owner/repo）");String tok=credential.trim();if(tok.isEmpty()||tok.length()>300||!tok.startsWith("github_pat_"))throw new IOException("请输入 GitHub 细粒度访问令牌（github_pat_ 开头）");Reply user=request("GET","/user",tok,null);require(user,200,"GitHub 登录");long id=user.body.optLong("id");String login=user.body.optString("login");if(id<=0||login.isEmpty())throw new IOException("账号验证失败");Reply repo=request("GET","/repos/"+REPO,tok,null);require(repo,200,"仓库验证");if(!repo.body.optBoolean("private"))throw new IOException("同步仓库必须保持私有");String BRANCH=repo.body.optString("default_branch");if(BRANCH.isEmpty())throw new IOException("请先在私有仓库创建 README 初始化仓库");Reply branch=request("GET","/repos/"+REPO+"/branches/"+java.net.URLEncoder.encode(BRANCH,"UTF-8"),tok,null);require(branch,200,"同步分支验证");String encrypted=encrypt(tok);synchronized(ProgressSync.class){prefs.edit().putString("credential",encrypted).putString("login",login).putString("repo",REPO).putString("branch",BRANCH).putLong("account",id).putLong("last",0).putBoolean("auto",false).commit();}schedule();}catch(Exception e){error=e instanceof IOException?e.getMessage():"登录失败，请检查网络或令牌";}finally{finish(error);}});}
    void logout(){synchronized(ProgressSync.class){if(busy)return;prefs.edit().remove("credential").remove("login").remove("repo").remove("branch").remove("account").remove("last").remove("error").putBoolean("auto",false).commit();}schedule();}
    void setAuto(boolean auto){synchronized(ProgressSync.class){if(prefs.getString("login","").isEmpty())return;prefs.edit().putBoolean("auto",auto).commit();}schedule();if(auto)maybe();}
    void schedule(){JobScheduler j=(JobScheduler)ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);if(j==null)return;try{if(prefs.getBoolean("auto",false)&&!prefs.getString("login","").isEmpty()){boolean exists=false;for(JobInfo info:j.getAllPendingJobs())if(info.getId()==JOB)exists=true;if(!exists)j.schedule(new JobInfo.Builder(JOB,new ComponentName(ctx,SyncJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPeriodic(PERIOD).setPersisted(true).build());}else j.cancel(JOB);}catch(Exception ignored){}}
    boolean due(){return prefs.getBoolean("auto",false)&&!prefs.getString("login","").isEmpty()&&System.currentTimeMillis()-prefs.getLong("last",0)>=PERIOD;}
    void maybe(){if(due())sync(null);}
    boolean sync(Runnable complete){if(prefs.getString("login","").isEmpty()||!claim())return false;WORK.execute(()->{String error=null;try{perform();}catch(Exception e){error=e instanceof IOException?e.getMessage():"同步失败，已保留本地记录，请稍后重试";}finally{finish(error);if(complete!=null)complete.run();}});return true;}
    private void perform()throws Exception{String tok=token();String REPO=prefs.getString("repo",""),BRANCH=prefs.getString("branch","");if(REPO.isEmpty()||BRANCH.isEmpty())throw new IOException("请重新连接独立私有仓库");long id=prefs.getLong("account",0);if(id<=0)throw new IOException("账号无效，请重新登录");Reply repo=request("GET","/repos/"+REPO,tok,null);require(repo,200,"仓库验证");if(!repo.body.optBoolean("private"))throw new IOException("仓库已不是私有仓库，已停止同步");String path="/repos/"+REPO+"/contents/progress/"+id+".json";
        for(int retry=0;retry<3;retry++){Reply r=request("GET",path+"?ref="+java.net.URLEncoder.encode(BRANCH,"UTF-8"),tok,null);JSONObject remote=empty();String sha="";if(r.code==200){sha=r.body.optString("sha");if(!"base64".equals(r.body.optString("encoding"))||sha.isEmpty())throw new IOException("云端记录格式不支持");remote=parse(new String(Base64.decode(r.body.getString("content"),Base64.DEFAULT),StandardCharsets.UTF_8));}else if(r.code!=404)require(r,200,"读取进度");JSONObject merged=merge(parse(journal()),remote);String data=merged.toString();if(data.getBytes(StandardCharsets.UTF_8).length>MAX)throw new IOException("同步记录已超过容量，请保留本地备份");JSONObject body=new JSONObject().put("message","Sync Zhixi study progress").put("content",Base64.encodeToString(data.getBytes(StandardCharsets.UTF_8),Base64.NO_WRAP)).put("branch",BRANCH);if(!sha.isEmpty())body.put("sha",sha);Reply wr=request("PUT",path,tok,body);if(wr.code==200||wr.code==201){if(putJournal(data).isEmpty())throw new IOException("云端已保存，本地合并失败，请重新同步");prefs.edit().putLong("last",System.currentTimeMillis()).remove("error").commit();return;}if(wr.code==409||wr.code==422){continue;}require(wr,200,"上传进度");}throw new IOException("其他设备正在更新，请稍后重试");}
}


