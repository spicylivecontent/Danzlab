package se.danslab;
import java.util.*;
final class CategoryFilters {
    static final int MAX=40;
    static ArrayList<String> parse(String text){
        ArrayList<String> result=new ArrayList<>();
        for(String part:text.split("[,;\\n]")){
            String s=part.trim().replaceAll("\\s+"," ");
            if(!s.isEmpty()&&s.length()<=80&&!has(result,s)&&result.size()<MAX)result.add(s);
        }
        return result;
    }
    static boolean has(Collection<String> items,String label){for(String item:items)if(item.equalsIgnoreCase(label))return true;return false;}
    static String toggle(String current,String label){
        ArrayList<String> selected=parse(current);
        if(has(selected,label))selected.removeIf(s->s.equalsIgnoreCase(label));else if(selected.size()<MAX)selected.add(label);
        return String.join(", ",selected);
    }
}
