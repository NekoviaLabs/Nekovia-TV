package ru.familynet.tv;

/** Favorite slot numbers are stable; only their display order changes. */
final class DockOrder {
    static final int MAX=8;
    static final String DEFAULT="01234567";
    private DockOrder() {}
    static int count(int n){return Math.max(1,Math.min(MAX,n));}
    static String normalized(String saved) {
        if(saved==null||(saved.length()!=4&&saved.length()!=MAX))return DEFAULT;
        int seen=0;
        for(int i=0;i<saved.length();i++){
            int n=saved.charAt(i)-'0';
            if(n<0||n>=saved.length()||(seen&(1<<n))!=0)return DEFAULT;
            seen|=1<<n;
        }
        return saved.length()==4?saved+"4567":saved;
    }
    static int indexOf(String order,int slot) {return slot<0||slot>=MAX?-1:normalized(order).indexOf((char)('0'+slot));}
    static String moveTo(String existing,int slot,int position) {
        String order=normalized(existing);
        int from=indexOf(order,slot);
        if(from<0||position<0||position>=MAX||position==from)return order;
        StringBuilder next=new StringBuilder(order);
        next.deleteCharAt(from);
        next.insert(position,(char)('0'+slot));
        return next.toString();
    }
    static String moveBy(String order,int slot,int offset) {
        int position=indexOf(order,slot);
        if(position<0)return normalized(order);
        return moveTo(order,slot,Math.max(0,Math.min(MAX-1,position+offset)));
    }
}
