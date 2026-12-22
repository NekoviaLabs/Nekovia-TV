package ru.nekovia.tv;
// Adapted from Khata (MIT), Copyright (c) 2026 Gathin and Petro Melnyk. See THIRD-PARTY-NOTICES.md.

import android.content.Context;
import android.net.nsd.NsdManager;
import android.net.nsd.NsdServiceInfo;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Browse HA's published DNS-SD service; resolving is queued for Android versions allowing only one at a time. */
final class HaDiscovery implements AutoCloseable {
    interface Listener { void found(String name, String url); }
    private final NsdManager manager;
    private final Listener listener;
    private final Queue<NsdServiceInfo> queue = new ArrayDeque<>();
    private final Set<String> queued = new HashSet<>();
    private boolean resolving;private volatile boolean closed;
    private final Map<String,Integer> attempts=new HashMap<>();
    private final android.os.Handler ui=new android.os.Handler(android.os.Looper.getMainLooper());
    private int resolution;
    private NsdManager.DiscoveryListener discovery;
    HaDiscovery(Context context, Listener listener) {
        manager = (NsdManager) context.getSystemService(Context.NSD_SERVICE);
        this.listener = listener;
    }
    void start() {
        discovery = new NsdManager.DiscoveryListener() {
            @Override public void onDiscoveryStarted(String type) {}
            @Override public void onDiscoveryStopped(String type) {}
            @Override public void onStartDiscoveryFailed(String type, int error) { close(); }
            @Override public void onStopDiscoveryFailed(String type, int error) {}
            @Override public void onServiceLost(NsdServiceInfo service) {synchronized(HaDiscovery.this){queued.remove(service.getServiceName());attempts.remove(service.getServiceName());}}
            @Override public void onServiceFound(NsdServiceInfo service) {
                synchronized (HaDiscovery.this) {
                    if (closed || !queued.add(service.getServiceName())) return;
                    queue.add(service); next();
                }
            }
        };
        try { manager.discoverServices("_home-assistant._tcp.", NsdManager.PROTOCOL_DNS_SD, discovery); }
        catch (RuntimeException e) { close(); }
    }
    private synchronized void next() {
        if (closed || resolving || queue.isEmpty()) return;
        resolving = true;final int request=++resolution;NsdServiceInfo entry=queue.remove();
        ui.postDelayed(()->failed(request,entry),4000L);
        try {
            manager.resolveService(entry, new NsdManager.ResolveListener() {
                @Override public void onResolveFailed(NsdServiceInfo service, int error) { failed(request,entry); }
                @Override public void onServiceResolved(NsdServiceInfo service) {
                    synchronized(HaDiscovery.this){if(closed||request!=resolution)return;}
                    InetAddress address = service.getHost();
                    if (android.os.Build.VERSION.SDK_INT >= 34) {
                        for (InetAddress candidate : service.getHostAddresses()) {
                            if (candidate instanceof java.net.Inet4Address && HaOrigin.privateAddress(candidate)) { address = candidate; break; }
                        }
                    }
                    if (!closed && address != null && HaOrigin.privateAddress(address) && service.getPort() > 0) {
                        String host = address.getHostAddress(); if (host.contains(":")) host = "[" + host + "]";
                        String scheme = "http";
                        byte[] internal = service.getAttributes().get("internal_url");
                        if (internal != null && new String(internal, StandardCharsets.UTF_8).startsWith("https://")) scheme = "https";
                        String url = scheme + "://" + host + ":" + service.getPort();
                        if (internal != null) {
                            try {
                                java.net.URI advertised = java.net.URI.create(new String(internal, StandardCharsets.UTF_8));
                                if (("https".equals(advertised.getScheme()) || "http".equals(advertised.getScheme()))
                                        && advertised.getHost() != null && advertised.getUserInfo() == null
                                        && advertised.getQuery() == null && advertised.getFragment() == null
                                        && (advertised.getPath().isEmpty() || "/".equals(advertised.getPath())))
                                    if(HaOrigin.advertisedMatches(advertised.toString(),address,InetAddress::getAllByName))url = RemoteHttp.origin(advertised.toString());
                            } catch (Exception ignored) {}
                        }
                        synchronized(HaDiscovery.this){if(!closed&&request==resolution&&queued.contains(service.getServiceName()))listener.found(service.getServiceName(),url);}
                    }
                    done(request);
                }
            });
        } catch (RuntimeException e) { failed(request,entry); }
    }
    private synchronized void failed(int request,NsdServiceInfo entry){
        if(closed||request!=resolution||!resolving)return;
        String name=entry.getServiceName();int count=attempts.getOrDefault(name,0)+1;attempts.put(name,count);
        if(count<3)ui.postDelayed(()->{synchronized(HaDiscovery.this){if(!closed&&queued.contains(name)){queue.add(entry);next();}}},700L*count);
        done(request);
    }
    private synchronized void done(int request) {if(request!=resolution||!resolving)return;resolution++;resolving = false; next(); }
    @Override public synchronized void close() {
        closed = true; queue.clear();ui.removeCallbacksAndMessages(null);
        if (discovery != null) {
            try { manager.stopServiceDiscovery(discovery); } catch (RuntimeException ignored) {}
            discovery = null;
        }
    }
}
