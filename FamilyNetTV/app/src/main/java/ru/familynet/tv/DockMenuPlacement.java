package ru.familynet.tv;

final class DockMenuPlacement {
    final int left, top, width, height;

    private DockMenuPlacement(int left,int top,int width,int height) {
        this.left=left;this.top=top;this.width=width;this.height=height;
    }

    static DockMenuPlacement near(int w,int h,int x,int y,int aw,int ah,int desiredW,int desiredH,int gap) {
        int padX=Math.min(gap,Math.max(0,(w-1)/2)),padY=Math.min(gap,Math.max(0,(h-1)/2));
        int width=Math.max(1,Math.min(desiredW,w-2*padX));
        int left=clamp(x+(aw-width)/2,padX,w-padX-width);
        int above=Math.max(0,y-gap-padY), below=Math.max(0,h-padY-(y+ah+gap));
        boolean useAbove=above>=desiredH||(below<desiredH&&above>=below);
        int available=useAbove?above:below;
        int height=Math.max(1,Math.min(desiredH,available>0?available:h-2*padY));
        int top=clamp(useAbove?y-gap-height:y+ah+gap,padY,h-padY-height);
        return new DockMenuPlacement(left,top,width,height);
    }

    private static int clamp(int x,int min,int max){return Math.max(min,Math.min(max,x));}
}
