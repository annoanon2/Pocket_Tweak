package dev.nova.deck;

import java.util.*;

/** Shared action sizes; packing uses half-slots without shrinking row touch targets. */
final class ControlSizePolicy {
    static final String SMALL="small",NORMAL="normal",WIDE="wide";
    static final int ROW_UNITS=24,MIN_SIZE=1,MAX_SIZE=6,MAX_HEIGHT=3;
    /** Empty space a removed control leaves behind, so the controls after it stay where they are. */
    static final String GAP_PREFIX="gap:";
    // A stored size packs width (1–6, quarters of a row) and height (rows) as width + 10 × (height − 1).
    static int widthOf(int stored){return stored%10;}
    static int heightOf(int stored){return stored/10+1;}
    static int store(int width,int height){return width+10*(Math.max(1,Math.min(MAX_HEIGHT,height))-1);}
    static int explicitHeight(String id,String explicit){Integer value=sizeMap(explicit).get(id);return value==null?1:heightOf(value);}
    static boolean isGap(String id){return id!=null&&id.startsWith(GAP_PREFIX);}
    static Sizes resizeHeight(String id,String small,String wide,String explicit,int columns,boolean grow){
        LinkedHashSet<String> smallIds=ids(small),wideIds=ids(wide);LinkedHashMap<String,Integer> sizes=sizeMap(explicit);
        if(!ControlLogic.action(id))return new Sizes(small,wide,explicit,false);
        Integer selected=sizes.get(id);int width,height=selected==null?1:heightOf(selected);
        if(selected!=null)width=widthOf(selected);
        else{int legacyUnits=wideIds.contains(id)?ROW_UNITS*2/ControlLogic.actionColumns(columns):smallIds.contains(id)?ROW_UNITS/(ControlLogic.actionColumns(columns)*2):ROW_UNITS/ControlLogic.actionColumns(columns);width=Math.max(MIN_SIZE,Math.min(MAX_SIZE,Math.round(legacyUnits/4f)));}
        int next=grow?Math.min(MAX_HEIGHT,height+1):Math.max(1,height-1);
        if(next==height)return new Sizes(small,wide,explicit,false);
        smallIds.remove(id);wideIds.remove(id);sizes.put(id,store(width,next));
        return new Sizes(smallIds,wideIds,sizes,true);
    }
    private ControlSizePolicy() { }
    /** {width, height} as the grid shows it now (older small/wide sizes converted). */
    static int[] current(String id,String small,String wide,String explicit,int columns){
        Integer stored=sizeMap(explicit).get(id);
        if(stored!=null)return new int[]{widthOf(stored),heightOf(stored)};
        int count=ControlLogic.actionColumns(columns);
        int units=ids(wide).contains(id)?ROW_UNITS*2/count:ids(small).contains(id)?ROW_UNITS/(count*2):ROW_UNITS/count;
        return new int[]{Math.max(MIN_SIZE,Math.min(MAX_SIZE,Math.round(units/4f))),1};
    }
    /** Sets an exact size (hold a widget → Small / Large and fine-tuning). */
    static Sizes set(String id,String small,String wide,String explicit,int width,int height){
        LinkedHashSet<String> smallIds=ids(small),wideIds=ids(wide);LinkedHashMap<String,Integer> sizes=sizeMap(explicit);
        if(!ControlLogic.action(id))return new Sizes(small,wide,explicit,false);
        int stored=store(Math.max(MIN_SIZE,Math.min(MAX_SIZE,width)),height);
        Integer before=sizes.get(id);
        if(before!=null&&before==stored)return new Sizes(small,wide,explicit,false);
        smallIds.remove(id);wideIds.remove(id);sizes.put(id,stored);
        return new Sizes(smallIds,wideIds,sizes,true);
    }

    static String mode(String id,String small,String wide){
        return ids(wide).contains(id)?WIDE:ids(small).contains(id)?SMALL:NORMAL;
    }
    static boolean growFromTap(float x,float width){return width>0&&x>=width/2f;}
    static boolean tapGrows(String id,float x,float width,String small,String wide,String explicit,int columns){
        Integer selected=sizeMap(explicit).get(id);
        if(selected!=null)return widthOf(selected)==MIN_SIZE||growFromTap(x,width);
        int count=ControlLogic.actionColumns(columns);
        int legacyUnits=ids(wide).contains(id)?ROW_UNITS*2/count:ids(small).contains(id)?ROW_UNITS/(count*2):ROW_UNITS/count;
        return legacyUnits<=MIN_SIZE*4||growFromTap(x,width);
    }
    static Sizes resize(String id,String small,String wide,String explicit,int columns,boolean grow){
        LinkedHashSet<String> smallIds=ids(small),wideIds=ids(wide);LinkedHashMap<String,Integer> sizes=sizeMap(explicit);
        if(!ControlLogic.action(id))return new Sizes(small,wide,explicit,false);
        Integer stored=sizes.get(id);int next=0,height=stored==null?1:heightOf(stored);Integer selected=stored==null?null:widthOf(stored);
        if(selected!=null){
            int candidate=grow?Math.min(MAX_SIZE,selected+1):Math.max(MIN_SIZE,selected-1);
            if(candidate==selected)return new Sizes(small,wide,explicit,false);
            next=candidate;
        }
        else{
            int legacyUnits=wideIds.contains(id)?ROW_UNITS*2/ControlLogic.actionColumns(columns):smallIds.contains(id)?ROW_UNITS/(ControlLogic.actionColumns(columns)*2):ROW_UNITS/ControlLogic.actionColumns(columns);
            if(grow){for(int candidate=MIN_SIZE;candidate<=MAX_SIZE;candidate++)if(candidate*4>legacyUnits){next=candidate;break;}}
            else{for(int candidate=MAX_SIZE;candidate>=MIN_SIZE;candidate--)if(candidate*4<legacyUnits){next=candidate;break;}}
        }
        if(next==0)return new Sizes(small,wide,explicit,false);
        smallIds.remove(id);wideIds.remove(id);sizes.put(id,store(next,height));
        return new Sizes(smallIds,wideIds,sizes,true);
    }
    static int explicitSize(String id,String explicit){Integer value=sizeMap(explicit).get(id);return value==null?0:widthOf(value);}
    static String normalizeSizes(String explicit){return encode(sizeMap(explicit));}
    static String sizeLabel(String id,String small,String wide,String explicit){int selected=explicitSize(id,explicit);return selected>0?Integer.toString(selected):mode(id,small,wide);}
    static String removeSize(String id,String explicit){LinkedHashMap<String,Integer> sizes=sizeMap(explicit);sizes.remove(id);return encode(sizes);}
    static int unitEdge(int width,int gap,int unit){return Math.round(unit*(width+gap)/(float)ROW_UNITS);}
    static int spanWidth(int width,int gap,int column,int span){return unitEdge(width,gap,column+span)-unitEdge(width,gap,column)-gap;}
    static String retainSizes(String explicit,List<String> activeAppIds){
        LinkedHashMap<String,Integer> kept=sizeMap(explicit);
        kept.entrySet().removeIf(entry->ControlCatalog.isApp(entry.getKey())&&(activeAppIds==null||!activeAppIds.contains(entry.getKey())));
        return encode(kept);
    }
    static boolean iconOnly(String id,String small,String explicit){return explicitSize(id,explicit)==MIN_SIZE||explicitSize(id,explicit)==0&&ids(small).contains(id);}
    static String retainSmall(String small,List<String> activeAppIds){
        LinkedHashSet<String> kept=ids(small);
        kept.removeIf(id->!ControlLogic.action(id)||ControlCatalog.isApp(id)&&(activeAppIds==null||!activeAppIds.contains(id)));
        return String.join(",",kept);
    }
    /**
     * Places controls in order, left to right: each goes at the first free spot at or after the
     * previous one, so tall controls (more than one row) push later ones around them, and gaps keep
     * their space.
     */
    static List<ControlLogic.GridPlacement> pack(List<String> controls,String small,String wide,String explicit,int columns,int minimumTapUnits){
        int columnCount=ControlLogic.actionColumns(columns),row=0,column=0;
        List<ControlLogic.GridPlacement> result=new ArrayList<>();if(controls==null)return result;
        Set<String> smallIds=ids(small),wideIds=ids(wide);Map<String,Integer> sizes=sizeMap(explicit);
        List<boolean[]> occupied=new ArrayList<>();
        for(String entry:controls){
            String id=isGap(entry)?entry.substring(GAP_PREFIX.length()):entry;
            Integer stored=sizes.get(id);Integer size=stored==null?null:widthOf(stored);int height=stored==null?1:heightOf(stored);
            int normalSpan=ROW_UNITS/columnCount;
            int span=size!=null?size*4:wideIds.contains(id)?ROW_UNITS*2/columnCount:smallIds.contains(id)?ROW_UNITS/(columnCount*2):normalSpan;
            if(size==null&&smallIds.contains(id)&&span<Math.max(1,minimumTapUnits))span=Math.max(normalSpan,minimumTapUnits);
            if(size!=null&&span<Math.max(1,minimumTapUnits))span=Math.max(normalSpan,minimumTapUnits);
            span=Math.min(ROW_UNITS,span);
            while(true){
                if(column+span>ROW_UNITS){row++;column=0;continue;}
                if(free(occupied,row,column,span,height))break;
                column++;
            }
            for(int r=row;r<row+height;r++){while(occupied.size()<=r)occupied.add(new boolean[ROW_UNITS]);for(int c=column;c<column+span;c++)occupied.get(r)[c]=true;}
            result.add(new ControlLogic.GridPlacement(entry,row,column,span,height));column+=span;
            if(column==ROW_UNITS){row++;column=0;}
        }
        return result;
    }
    private static boolean free(List<boolean[]> occupied,int row,int column,int span,int height){
        for(int r=row;r<row+height;r++){if(r>=occupied.size())return true;for(int c=column;c<column+span;c++)if(occupied.get(r)[c])return false;}
        return true;
    }
    private static LinkedHashMap<String,Integer> sizeMap(String value){
        LinkedHashMap<String,Integer> result=new LinkedHashMap<>();
        if(value==null||value.isEmpty())return result;
        for(String item:value.split(",")){
            int separator=item.lastIndexOf(':');if(separator<=0||separator==item.length()-1)continue;
            String id=item.substring(0,separator);if(!ControlLogic.action(id))continue;
            try{int size=Integer.parseInt(item.substring(separator+1));int width=widthOf(size),height=heightOf(size);if(width>=MIN_SIZE&&width<=MAX_SIZE&&height>=1&&height<=MAX_HEIGHT)result.put(id,size);}catch(NumberFormatException ignored){}
        }
        return result;
    }
    private static String encode(Map<String,Integer> values){
        List<String> entries=new ArrayList<>();for(Map.Entry<String,Integer> entry:values.entrySet())entries.add(entry.getKey()+":"+entry.getValue());return String.join(",",entries);
    }
    private static LinkedHashSet<String> ids(String value){
        LinkedHashSet<String> result=new LinkedHashSet<>();
        for(String id:ControlLogic.cleanHidden(value).split(","))if(!id.isEmpty()&&ControlLogic.action(id))result.add(id);
        return result;
    }
    static final class Sizes {
        final String small,wide,explicit;
        final boolean changed;
        Sizes(Set<String> small,Set<String> wide,Map<String,Integer> explicit,boolean changed){this(String.join(",",small),String.join(",",wide),encode(explicit),changed);}
        Sizes(String small,String wide,String explicit,boolean changed){this.small=small;this.wide=wide;this.explicit=explicit;this.changed=changed;}
    }
}
