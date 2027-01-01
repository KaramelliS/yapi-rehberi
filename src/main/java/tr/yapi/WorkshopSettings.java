package tr.yapi;
import com.google.gson.Gson;
import java.nio.file.*;

final class WorkshopSettings {
    boolean smart=true;
    boolean compact=false;
    int ghosts=40;
    int opacity=18;
    boolean adaptive=true;
    int ghostBudget(int fps){
        if(!adaptive||fps<=0)return ghosts;
        return Math.min(ghosts,fps<35?12:fps<55?24:fps<80?40:ghosts);
    }
    private static Path path(){return Path.of(System.getProperty("user.home"),".yapi-rehberi","workshop-settings.json");}
    static WorkshopSettings load(){
        try{
            if(Files.size(path())>4096)return new WorkshopSettings();
            var s=new Gson().fromJson(Files.readString(path()),WorkshopSettings.class);
            if(s!=null){s.ghosts=Math.max(1,Math.min(160,s.ghosts));s.opacity=Math.max(6,Math.min(45,s.opacity));return s;}
        }catch(Exception ignored){}
        return new WorkshopSettings();
    }
    void save()throws java.io.IOException{TemplateStore.atomic(path(),new Gson().toJson(this));}
}
