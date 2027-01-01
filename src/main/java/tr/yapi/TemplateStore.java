package tr.yapi;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Stream;

/** Named, local templates. MCP history is read-only in the library. */
final class TemplateStore {
    static final long MAX_PLAN=6_000_000L;
    private static final Gson JSON=new Gson();
    record Meta(String id,String name,String tags,boolean favorite,long created,long used,
                int width,int height,int depth,int blocks) {}
    record Entry(Meta meta,Path plan,boolean history) {}
    private final Path root;
    TemplateStore(Path root){this.root=root;}
    void seed() throws IOException {
        for(String slug:List.of("kiraz","pazar","kule","sera","orman")){
            Path flag=root.resolve(".starter-"+slug);
            if(Files.exists(flag))continue;
            try(var in=TemplateStore.class.getResourceAsStream("/starter/"+slug+".json")){
                if(in==null)throw new IOException("Hazır plan bulunamadı "+slug);
                save(new String(in.readAllBytes(),StandardCharsets.UTF_8),"","Hazır");
                atomic(flag,"1");
            }
        }
    }
    static Path activeDir(){
        Path local=net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("yapi-rehberi");
        return Files.isDirectory(local)?local:Path.of(System.getProperty("user.home"),".yapi-rehberi");
    }
    static TemplateStore shared(){return new TemplateStore(Path.of(System.getProperty("user.home"),".yapi-rehberi","templates"));}
    static String read(Path p)throws IOException{
        if(Files.size(p)>MAX_PLAN) throw new IOException("Plan çok büyük");
        return Files.readString(p);
    }
    static void atomic(Path file,String data)throws IOException{
        Files.createDirectories(file.getParent());
        Path temp=Files.createTempFile(file.getParent(),".yapi-",".tmp");
        try {
            Files.writeString(temp,data);
            try{Files.move(temp,file,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException ex){Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);}
        } finally{Files.deleteIfExists(temp);}
    }
    private static String clean(String s,int max){
        if(s==null)return "";
        s=s.replaceAll("[\\p{Cntrl}]"," ").strip();
        return s.substring(0,Math.min(max,s.length()));
    }
    static Meta meta(String id,String name,String tags,boolean favorite,long created,long used,Plan.Book b){
        String n=clean(name,48);
        if(n.isBlank())n=clean(b.title(),48);
        return new Meta(id,n,clean(tags,80),favorite,created,used,b.width(),
            b.layers().stream().mapToInt(l->l.step().y()).max().orElse(0)+1,b.depth(),
            b.counts().values().stream().mapToInt(i->i).sum());
    }
    private Path folder(String id){
        if(!id.matches("[a-f0-9-]{36}"))throw new IllegalArgumentException("Geçersiz şablon");
        return root.resolve(id);
    }
    Entry save(String json,String name,String tags)throws IOException{
        if(json.getBytes(StandardCharsets.UTF_8).length>MAX_PLAN)throw new IOException("Plan çok büyük");
        var book=Plan.read(json);
        var id=UUID.randomUUID().toString();
        long now=System.currentTimeMillis();
        Meta m=meta(id,name,tags,false,now,now,book);
        Path dir=folder(id);
        Files.createDirectories(root);
        Files.createDirectory(dir);
        try {
            atomic(dir.resolve("plan.json"),json);
            atomic(dir.resolve("meta.json"),JSON.toJson(m));
        } catch(IOException ex){
            Files.deleteIfExists(dir.resolve("meta.json"));
            Files.deleteIfExists(dir.resolve("plan.json"));
            Files.deleteIfExists(dir);
            throw ex;
        }
        return new Entry(m,dir.resolve("plan.json"),false);
    }
    Entry edit(Entry e,String name,String tags,boolean favorite)throws IOException{
        if(e.history())throw new IOException("Önce geçmişteki planı kütüphaneye kaydet");
        Meta old=e.meta();
        String n=clean(name,48);
        if(n.isBlank())n=old.name();
        Meta m=new Meta(old.id(),n,clean(tags,80),favorite,old.created(),old.used(),
            old.width(),old.height(),old.depth(),old.blocks());
        atomic(folder(m.id()).resolve("meta.json"),JSON.toJson(m));
        return new Entry(m,e.plan(),false);
    }
    void touch(Entry e)throws IOException{
        if(e.history())return;
        Meta m=e.meta();
        Meta n=new Meta(m.id(),m.name(),m.tags(),m.favorite(),m.created(),System.currentTimeMillis(),
            m.width(),m.height(),m.depth(),m.blocks());
        atomic(folder(m.id()).resolve("meta.json"),JSON.toJson(n));
    }
    void delete(Entry e)throws IOException{
        if(e.history())throw new IOException("MCP geçmişi silinmez");
        Path d=folder(e.meta().id());
        Files.deleteIfExists(d.resolve("meta.json"));
        Files.deleteIfExists(d.resolve("plan.json"));
        try{Files.deleteIfExists(d);}catch(DirectoryNotEmptyException ignored){}
    }
    List<Entry> list()throws IOException{
        Files.createDirectories(root);
        var entries=new ArrayList<Entry>();
        try(Stream<Path> dirs=Files.list(root)){
            for(Path d:dirs.filter(Files::isDirectory).toList()){
                try{
                    Path p=d.resolve("meta.json"), plan=d.resolve("plan.json");
                    if(!Files.isRegularFile(p)||!Files.isRegularFile(plan)||Files.size(p)>32_768)continue;
                    Meta m=JSON.fromJson(Files.readString(p),Meta.class);
                    if(m==null || !d.getFileName().toString().equals(m.id())||m.name()==null||m.tags()==null)continue;
                    folder(m.id());
                    entries.add(new Entry(m,plan,false));
                }catch(Exception ignored){}
            }
        }
        entries.sort(Comparator.comparing((Entry e)->!e.meta().favorite())
            .thenComparing(Comparator.comparingLong((Entry e)->e.meta().used()).reversed()));
        return entries;
    }
    List<Entry> history()throws IOException{
        var entries=new ArrayList<Entry>();
        Path dir=activeDir().resolve("plans");
        if(!Files.isDirectory(dir))return entries;
        try(var files=Files.list(dir)){
            for(Path p:files.filter(f->f.getFileName().toString().matches("[a-f0-9]{24}\\.json")).toList()){
                try{
                    var plan=Plan.read(read(p));
                    long date=Files.getLastModifiedTime(p).toMillis();
                    var m=meta(p.getFileName().toString(),plan.title(),"MCP geçmişi",false,date,date,plan);
                    entries.add(new Entry(m,p,true));
                }catch(Exception ignored){}
            }
        }
        entries.sort(Comparator.comparingLong((Entry e)->e.meta().used()).reversed());
        return entries;
    }
    static void publish(String json)throws Exception{publish(activeDir(),json);}
    static void publish(Path dir,String json)throws Exception{
        Plan.read(json);
        if(json.getBytes(StandardCharsets.UTF_8).length>MAX_PLAN)throw new IOException("Plan çok büyük");
        Path active=dir.resolve("active.json");
        if(Files.exists(active)){
            String prior=read(active);
            try{
                Plan.read(prior);
                String hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(prior.getBytes(StandardCharsets.UTF_8))).substring(0,24);
                Path archived=dir.resolve("plans").resolve(hash+".json");
                if(!Files.exists(archived))atomic(archived,prior);
            }catch(RuntimeException ex){throw new IOException("Mevcut plan geçersiz; değiştirilmedi.",ex);}
        }
        atomic(active,json);
    }
}
