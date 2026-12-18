package ru.familynet.tv;

public final class HomeViewportTest {
    private static void must(boolean condition){if(!condition)throw new AssertionError();}
    public static void main(String[] args) {
        must(HomeViewport.scale(1280,720)==1);
        must(HomeViewport.scale(1920,1080)==1.5f);
        int[][] windows={{873,393},{393,873},{640,320},{360,260},{1080,450}};
        for(int[] w:windows){
            float s=HomeViewport.scale(w[0],w[1]);
            must(s>0&&1280*s<=w[0]+1&&720*s<=w[1]+1);
            // The right weather area leaves more than enough width for the clock.
            must(w[0]-(320+2*42)*s>400*s);
        }
        must(!HomeViewport.allowsPanelCare(false));
        must(HomeViewport.allowsPanelCare(true));
        System.out.println("HomeViewportTest passed");
    }
}
