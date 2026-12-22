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
    private boolean resolving, closed;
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
            @Override public void onServiceLost(NsdServiceInfo service) {}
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
        resolving = true;
        try {
            manager.resolveService(queue.remove(), new NsdManager.ResolveListener() {
                @Override public void onResolveFailed(NsdServiceInfo service, int error) { done(); }
                @Override public void onServiceResolved(NsdServiceInfo service) {
                    InetAddress address = service.getHost();
                    if (android.os.Build.VERSION.SDK_INT >= 34) {
                        for (InetAddress candidate : service.getHostAddresses()) {
                            if (candidate instanceof java.net.Inet4Address && candidate.isSiteLocalAddress()) { address = candidate; break; }
                        }
                    }
                    if (!closed && address != null && (address.isSiteLocalAddress() ||
                            (address.getAddress().length == 16 && (address.getAddress()[0] & 0xFE) == 0xFC)) && service.getPort() > 0) {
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
                                    url = RemoteHttp.origin(advertised.toString());
                            } catch (Exception ignored) {}
                        }
                        listener.found(service.getServiceName(), url);
                    }
                    done();
                }
            });
        } catch (RuntimeException e) { done(); }
    }
    private synchronized void done() { resolving = false; next(); }
    @Override public synchronized void close() {
        closed = true; queue.clear();
        if (discovery != null) {
            try { manager.stopServiceDiscovery(discovery); } catch (RuntimeException ignored) {}
            discovery = null;
        }
    }
}
