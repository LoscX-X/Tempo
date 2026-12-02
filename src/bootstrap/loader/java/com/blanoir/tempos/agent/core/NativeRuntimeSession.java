package com.blanoir.tempos.agent.core;

import com.blanoir.tempos.api.Branding;
import com.blanoir.tempos.api.LoadMode;
import com.blanoir.tempos.api.bridge.AgentBridge;
import com.blanoir.tempos.api.bridge.RuntimeBridge;
import com.blanoir.tempos.loader.mapping.VersionMappings;
import com.blanoir.tempos.loader.asm.TransformCoordinator;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** Owns native runtime lifecycle, dependency configuration and startup status aggregation. */
final class NativeRuntimeSession {
    private final TransformCoordinator transforms;

    NativeRuntimeSession(TransformCoordinator transforms) {
        this.transforms = transforms;
    }

    private RuntimeLoader runtime;
    private ClassLoader runtimeGameLoader;
    private String dependencyManifest;
    private String dependencyHash;
    private boolean starting;

    synchronized void configureDependencies(String manifest, String hash) {
        dependencyManifest = manifest;
        dependencyHash = hash;
    }

    String startupStatus() {
        RuntimeLoader current;
        ClassLoader gameLoader;
        synchronized (this) {
            current = runtime;
            gameLoader = runtimeGameLoader;
        }
        if (current == null) return "WAITING:runtime-start";
        String status;
        try {
            status =
                    (String)
                            current.bridge()
                                    .getClass()
                                    .getMethod("startupStatus")
                                    .invoke(current.bridge());
        } catch (ReflectiveOperationException failure) {
            status = "FAILED:startup-status:" + failure;
        }
        if (status.startsWith("READY:")) {
            String hooks = transforms.readiness(gameLoader, true);
            if (!hooks.startsWith("READY:")) status = hooks;
            else {
                int diagnostics = hooks.indexOf(';');
                if (diagnostics >= 0) status += hooks.substring(diagnostics);
            }
        }
        synchronized (this) {
            return runtime == current ? status : "WAITING:runtime-start";
        }
    }

    /** Starts the normal runtime after the native worker has identified the game loader. */
    boolean startRuntime(
            String homeText,
            String outerJarText,
            ClassLoader gameLoader,
            String hardwareId,
            Class<?> gameAgentBridge,
            Class<?> gameRuntimeBridge) {
        RuntimeLoader stale;
        String manifest, hash;
        synchronized (this) {
            if (starting) return false;
            if (runtime != null && !runtime.isReleased() && AgentBridge.isInstalled(runtime.bridge()))
                return true;
            starting = true;
            stale = runtime;
            runtime = null;
            runtimeGameLoader = null;
            manifest = dependencyManifest;
            hash = dependencyHash;
        }
        RuntimeLoader candidate = null;
        try {
            if (stale != null) {
                try {
                    stale.close();
                } catch (Exception failure) {
                    System.err.println(
                            Branding.prefix()
                                    + " Stale native runtime did not close cleanly: "
                                    + failure);
                }
            }
            Path home = Path.of(homeText).toAbsolutePath().normalize();
            Path outerJar = Path.of(outerJarText).toAbsolutePath().normalize();
            GameBridgePayload.verifyBootstrapApi();
            System.setProperty("tempos.home", home.toString());
            if (hardwareId != null && hardwareId.matches("TEMPOS(?:-[0-9A-F]{4}){6}")) {
                System.setProperty("tempos.hwid", hardwareId);
            }
            RuntimeLoader next =
                    RuntimeLoader.startNative(
                            outerJar,
                            home,
                            LoadMode.JVMTI,
                            gameLoader,
                            VersionMappings.version(),
                            manifest,
                            hash);
            candidate = next;
            next.onClosed(() -> runtimeClosed(next));
            next.attachGameBinding(
                    GameBridgePayload.bind(gameLoader, gameAgentBridge, gameRuntimeBridge, next.bridge()));
            RuntimeBridge previous = next.installBootstrap();
            if (previous != RuntimeBridge.NOOP && previous != next.bridge()) previous.close();
            synchronized (this) {
                if (next.isReleased()) throw new IllegalStateException("Native runtime closed during startup");
                runtime = next;
                runtimeGameLoader = gameLoader;
            }
            log(
                    home,
                    "active: mode=JVMTI; apiLoader=bootstrap; gameLoader="
                            + gameLoader
                            + "; payload="
                            + outerJar);
            System.out.println(
                    Branding.prefix() + " Native JVMTI runtime active; gameLoader=" + gameLoader);
            return true;
        } catch (Throwable failure) {
            if (candidate != null) {
                try {
                    candidate.close();
                } catch (Throwable cleanup) {
                    if (failure != cleanup) failure.addSuppressed(cleanup);
                }
            }
            try {
                log(Path.of(homeText).toAbsolutePath().normalize(), "start failed: " + failure);
            } catch (Throwable ignored) {
            }
            System.err.println(
                    Branding.prefix() + " Native JVMTI runtime startup failed: " + failure);
            failure.printStackTrace(System.err);
            return false;
        } finally {
            synchronized (this) {
                starting = false;
            }
        }
    }

    private void runtimeClosed(RuntimeLoader expected) {
        synchronized (this) {
            if (runtime != expected) return;
            runtime = null;
            runtimeGameLoader = null;
        }
    }

    private static void log(Path home, String line) {
        try {
            Files.createDirectories(home.resolve("logs"));
            Files.writeString(
                    home.resolve("logs/bridge.log"),
                    line + System.lineSeparator(),
                    StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND);
        } catch (Throwable ignored) {
        }
    }
}
