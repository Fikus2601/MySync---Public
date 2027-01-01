package cz.mysync.app;

import java.io.*;
import java.util.*;
import static java.nio.charset.StandardCharsets.UTF_8;

/** Curated, independent catalogue of field identifiers and units; wire decoding needs no catalogue. */
final class FitProfile {
    static final class Info {
        final String name,unit,kind;
        final double scale,offset;
        Info(String name,String unit,double scale,double offset,String kind){
            this.name=name;this.unit=unit;this.scale=scale>0&&Double.isFinite(scale)?scale:1;
            this.offset=Double.isFinite(offset)?offset:0;this.kind=kind;
        }
        boolean numeric(){return kind.equals("number")||kind.equals("observed")||kind.equals("developer");}
    }
    final Map<Integer,String> messages=new HashMap<>();
    final Map<Integer,Info> fields=new HashMap<>();
    final Map<String,String> enums=new HashMap<>();
    static FitProfile read(InputStream in)throws IOException{
        FitProfile p=new FitProfile();
        try(BufferedReader r=new BufferedReader(new InputStreamReader(in,UTF_8))){
            String line;while((line=r.readLine())!=null){
                String[] a=line.split("\t",-1);
                if(a[0].equals("M"))p.messages.put(Integer.parseInt(a[1]),a[2]);
                else if(a[0].equals("F"))p.fields.put(Integer.parseInt(a[1])*256+Integer.parseInt(a[2]),new Info(a[3],a[4],Double.parseDouble(a[5]),Double.parseDouble(a[6]),a[7]));
                else if(a[0].equals("E"))p.enums.put(a[1]+":"+a[2],a[3]);
            }
        }
        return p;
    }
    String message(int m){return messages.getOrDefault(m,"message_"+m);}
    Info info(int m,int f){
        Info i=fields.get(m*256+f);
        if(i==null&&f==253)return new Info("timestamp","s",1,0,"id");
        if(i==null&&f==254&&m!=225)return new Info("message_index","",1,0,"id");
        return i;
    }
    String enumName(String type,String raw){return enums.getOrDefault(type+":"+raw,raw);}
    static String label(String n){
        switch(n){
        case "heart_rate":return "Tepová frekvence";
        case "enhanced_respiration_rate":return "Dechová frekvence";
        case "respiration_rate":return "Dechová frekvence (základní pole)";
        case "step_speed_loss":return "Ztráta rychlosti kroku";
        case "step_speed_loss_ratio":return "Poměr ztráty rychlosti kroku";
        case "avg_step_speed_loss":return "Průměrná ztráta rychlosti kroku";
        case "avg_step_speed_loss_ratio":return "Průměrný poměr ztráty rychlosti kroku";
        case "vertical_oscillation":return "Vertikální oscilace";
        case "vertical_ratio":return "Vertikální poměr";
        case "stance_time":return "Doba kontaktu se zemí";
        case "stance_time_balance":return "Vyvážení kontaktu se zemí";
        case "stance_time_percent":return "Podíl kontaktu se zemí";
        case "step_length":return "Délka kroku";
        case "cadence":return "Kadence";
        case "fractional_cadence":return "Zlomková kadence";
        case "power":return "Výkon";
        case "speed":case "enhanced_speed":return "Rychlost";
        case "altitude":case "enhanced_altitude":return "Nadmořská výška";
        case "distance":return "Vzdálenost";
        case "total_distance":return "Celková vzdálenost";
        case "total_elapsed_time":return "Celkový čas";
        case "total_timer_time":return "Čas aktivity";
        case "total_calories":return "Kalorie";
        case "total_training_effect":return "Aerobní tréninkový efekt";
        case "total_anaerobic_training_effect":return "Anaerobní tréninkový efekt";
        case "stamina":return "Stamina";
        case "temperature":case "enhanced_temperature":return "Teplota";
        case "current_stress":return "Stres";
        case "timestamp":return "Časový údaj";
        case "position_lat":return "Zeměpisná šířka";
        case "position_long":return "Zeměpisná délka";
        case "pool_length":return "Délka bazénu";
        case "total_strokes":return "Počet záběrů";
        case "swim_stroke":return "Plavecký styl";
        case "repetitions":return "Opakování";
        case "weight":return "Hmotnost zátěže";
        default:return n.replace('_',' ');
        }
    }
    static String category(int m,Info i){
        if(i==null)return "Neznámé";
        if(m==0||m==23||m==206||m==207)return "Zařízení / technické";
        String n=i.name;
        if(n.contains("respiration")||n.contains("heart_rate")||n.contains("training_effect")||n.contains("stamina")||n.contains("stress")||m==78)return "Fyziologie";
        if(n.contains("step")||n.contains("stance")||n.contains("vertical")||n.contains("stroke")||n.contains("cadence")||n.contains("pedal")||n.contains("power_phase"))return "Dynamika";
        if(n.contains("position_lat")||n.contains("position_long")||n.contains("altitude")||n.contains("gps")||n.equals("grade"))return "GPS / terén";
        return m==20||m==18||m==19||m==101||m==225?"Základní":"Ostatní";
    }
    static boolean variable(int m,int f){return m==20&&Arrays.asList(3,4,7,39,40,41,73,83,84,85,108,146,147).contains(f);}
}
