package dev.still.instafocus;

import java.util.List;
import static dev.still.instafocus.Tabs.Kind.*;
import dev.still.instafocus.Tabs.Box;
import dev.still.instafocus.Tabs.Item;
import dev.still.instafocus.Tabs.Kind;

public final class TabChecks {
    private static int n;
    private static void check(boolean ok,String label) {
        if (!ok) throw new AssertionError(label);
        n++;
    }
    private static void label(String s,Kind expected) {
        check(Tabs.identify(null,s)==expected, "label " + s);
    }
    private static void row(int width,int height,int density,boolean reverse) {
        int x=25,y=40,w=width*density,h=height*density;
        Tabs t=new Tabs(new Box(x,y,x+w,y+h),density);
        Kind[] buttons={HOME,SEARCH,OTHER,REELS,OTHER};
        Box[] boxes=new Box[5];
        for (int i=0;i<5;i++) {
            int k=reverse ? 4-i : i;
            Box b=boxes[i]=new Box(x+w*k/5,y+h-80*density,x+w*(k+1)/5,y+h-26*density);
            t.add(buttons[i],b);
            t.add(buttons[i],b); // repeated icon and parent
        }
        t.add(REELS,new Box(x+12,y+80,x+50,y+120));
        List<Item> hit=t.matches();
        check(hit.size()==2,"Expected only two tabs at "+width+"x"+height);
        check(hit.get(0).box==boxes[1] && hit.get(1).box==boxes[3],"Respect actual order");
        for (Item target:hit) for (int i:new int[]{0,2,4})
            check(!target.box.overlaps(boxes[i]),"Home, Create and Profile untouched");
    }
    private static Tabs phone(Kind... buttons) {
        Tabs t=new Tabs(new Box(0,0,360,800),1);
        for (int i=0;i<buttons.length;i++) t.add(buttons[i],new Box(i*60,720,i*60+60,770));
        return t;
    }
    public static void main(String[] args) {
        label("Reels",REELS);label("Reels, Tab 4 of 5",REELS);
        label("रील्स",REELS);label("Selected, Home, tab 1 of 5",HOME);
        label("Search and Explore",EXPLORE);label("खोजें",SEARCH);
        label("Search",SEARCH);label("Explore",EXPLORE);
        label("Home",HOME);label("Add to story",NONE);
        label("Reels shared with you",NONE);label("Create reel",NONE);
        label("Explore more",NONE);label("Reels by someone",NONE);
        label("New post",OTHER);label(null,NONE);
        check(Tabs.identify("com.instagram.lite:id/clips_tab",null)==REELS,"ID match");
        check(Tabs.identify("com.instagram.lite:id/search_tab",null)==SEARCH,"Search ID");
        for (int[] size:new int[][]{{320,640},{412,915},{600,960},{800,1280},{1280,800},{844,390}})
            for (int density=1;density<=3;density++)
                for (boolean reverse:new boolean[]{true,false}) row(size[0],size[1],density,reverse);
        for (int edge:new int[]{0,1110}) {
            Tabs t=new Tabs(new Box(0,0,1180,760),1);
            int y=100;
            for (Kind kind:new Kind[]{HOME,EXPLORE,REELS,OTHER,OTHER}) {
                t.add(kind,new Box(edge,y,edge+66,y+50));
                y+=66;
            }
            check(t.matches().size()==2,"Side rail "+edge);
        }
        check(phone(HOME,SEARCH,REELS).matches().size()==2,"Lite profile and create are unlabeled");
        List<Item> separate=phone(HOME,SEARCH,EXPLORE,REELS,OTHER).matches();
        check(separate.size()==2 && separate.get(0).kind==EXPLORE,"Keep separate Search");
        check(phone(SEARCH,REELS,OTHER).matches().isEmpty(),"No Home on share sheets or DMs");
        Tabs story=phone(HOME,OTHER);
        story.add(REELS,new Box(0,12,60,62));story.add(EXPLORE,new Box(100,120,162,160));
        check(story.matches().isEmpty(),"Story row and header intact");
        story.add(REELS,new Box(5,705,345,780));
        check(story.matches().isEmpty(),"Never cover wide controls");
        story.add(REELS,new Box(-5,710,35,750));
        check(story.matches().isEmpty(),"Offscreen control ignored");
        check(phone(HOME,REELS,REELS).matches().isEmpty(),"Ambiguous labels fail open");
        System.out.println("Passed "+n+" offline label and layout assertions.");
    }
}
