package com.blanoir.tempos.agent.core;

import com.blanoir.tempos.agent.PayloadCache;
import com.blanoir.tempos.api.LoadMode;
import com.blanoir.tempos.api.bridge.AgentBridge;
import com.blanoir.tempos.api.bridge.RuntimeBridge;

import java.io.IOException;
import java.lang.reflect.Method;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

final class RuntimeLoader implements AutoCloseable {
    private final URLClassLoader classLoader;
    private final RuntimeBridge bridge;
    private final Object ownershipLock = new Object();
    private AutoCloseable gameBinding;
    private boolean released;
    private boolean releaseFinished;
    private boolean ownerCallbackInstalled;
    private Runnable ownerCallback;

    private RuntimeLoader(URLClassLoader classLoader, RuntimeBridge bridge) {
        this.classLoader = classLoader;
        this.bridge = bridge;
    }

    static RuntimeLoader startNative(
            Path outerJar,
            Path home,
            LoadMode mode,
            ClassLoader gameLoader,
            String minecraftVersion)
            throws Exception {
        if (gameLoader == null) throw new IllegalArgumentException("gameLoader");
        return load(outerJar, home, mode, minecraftVersion, gameLoader, null);
    }

    static RuntimeLoader startNative(
            Path outerJar,
            Path home,
            LoadMode mode,
            ClassLoader gameLoader,
            String minecraftVersion,
            String manifest,
            String hash)
            throws Exception {
        if (gameLoader == null) throw new IllegalArgumentException("gameLoader");
        if (manifest == null || manifest.isBlank() || hash == null || hash.isBlank())
            throw new IllegalArgumentException(
                    "Exact dependency context is required by this bridge");
        return load(
                outerJar,
                home,
                mode,
                minecraftVersion,
                gameLoader,
                DependencyContext.resolve(home, outerJar, manifest, hash, minecraftVersion));
    }

    private static RuntimeLoader load(
            Path outerJar,
            Path home,
            LoadMode mode,
            String minecraftVersion,
            ClassLoader gameLoader,
            DependencyContext dependencies)
            throws Exception {
        Path runtimeJar =
                PayloadCache.extract(
                        outerJar,
                        dependencies != null && dependencies.temporary() ? dependencies.root() : home,
                        "META-INF/tempos/runtime/tempos-runtime.jar",
                        "tempos-runtime.jar");
        ClassLoader bridgeParent =
                new BridgeParentClassLoader(gameLoader, RuntimeLoader.class.getClassLoader());
        Path uiRuntime = dependencies == null ? resolveUiRuntime(home) : dependencies.ui();
        if (dependencies != null && dependencies.temporary())
            System.setProperty("tempos.dialogs.helper",
                    outerJar.toAbsolutePath().normalize().getParent().resolve("tempos-dialog.exe").toString());
        java.net.URL[] runtimeUrls =
                uiRuntime == null
                        ? new java.net.URL[] {runtimeJar.toUri().toURL()}
                        : new java.net.URL[] {
                            runtimeJar.toUri().toURL(), uiRuntime.toUri().toURL()
                        };
        URLClassLoader loader = new URLClassLoader(runtimeUrls, bridgeParent);
        Thread thread = Thread.currentThread();
        ClassLoader previousContext = thread.getContextClassLoader();
        RuntimeLoader candidate = null;
        RuntimeBridge bridge = null;
        boolean completionInstalled = false;
        try {
            thread.setContextClassLoader(loader);
            Class<?> entrypoint =
                    Class.forName("com.blanoir.tempos.runtime.RuntimeEntrypoint", true, loader);
            Method start =
                    dependencies == null
                            ? entrypoint.getMethod(
                                    "start", Path.class, Path.class, LoadMode.class, String.class)
                            : entrypoint.getMethod(
                                    "start",
                                    Path.class,
                                    Path.class,
                                    LoadMode.class,
                                    String.class,
                                    Path.class,
                                    Path.class);
            bridge =
                    (RuntimeBridge)
                            (dependencies == null
                                    ? start.invoke(null, home, outerJar, mode, minecraftVersion)
                                    : start.invoke(
                                            null,
                                            home,
                                            outerJar,
                                            mode,
                                            minecraftVersion,
                                            dependencies.root(),
                                            dependencies.module()));
            candidate = new RuntimeLoader(loader, bridge);
            bridge.getClass().getMethod("onClosed", Runnable.class)
                    .invoke(bridge, (Runnable) candidate::releaseOwned);
            completionInstalled = true;
            return candidate;
        } catch (Throwable failure) {
            if (candidate != null) {
                closeResource(failure, candidate::close);
                // An unregistered completion hook cannot finish ownership release for us.
                if (!completionInstalled) closeResource(failure, candidate::releaseOwned);
            } else {
                if (bridge != null) closeResource(failure, bridge::close);
                closeResource(failure, loader::close);
            }
            throw failure;
        } finally {
            thread.setContextClassLoader(previousContext);
        }
    }

    private static Path resolveUiRuntime(Path home) throws Exception {
        Path libraryRoot = home.resolve("libraries").toAbsolutePath().normalize();
        Path pointer = libraryRoot.resolve("tempos-ui-runtime.current");
        if (!Files.isRegularFile(pointer)) return null;

        String relative = Files.readString(pointer, StandardCharsets.UTF_8).trim();
        if (relative.isEmpty()) return null;
        Path library = libraryRoot.resolve(relative).normalize();
        if (!library.startsWith(libraryRoot)) {
            throw new IllegalStateException("Invalid Tempos UI runtime pointer: " + pointer);
        }
        if (!Files.isRegularFile(library)) {
            throw new IllegalStateException("Tempos UI runtime is missing: " + library);
        }
        return library;
    }

    RuntimeBridge bridge() {
        return bridge;
    }

    boolean isReleased() {
        synchronized (ownershipLock) {
            return released;
        }
    }

    void onClosed(Runnable callback) {
        java.util.Objects.requireNonNull(callback, "callback");
        boolean notify;
        synchronized (ownershipLock) {
            if (ownerCallbackInstalled) throw new IllegalStateException("Runtime owner callback already installed");
            ownerCallbackInstalled = true;
            notify = releaseFinished;
            if (!notify) ownerCallback = callback;
        }
        if (notify) callback.run();
    }

    void attachGameBinding(AutoCloseable binding) {
        java.util.Objects.requireNonNull(binding, "binding");
        IllegalStateException failure;
        synchronized (ownershipLock) {
            if (!released && gameBinding == null) {
                gameBinding = binding;
                return;
            }
            failure = new IllegalStateException("Runtime no longer accepts a game binding");
        }
        closeResource(failure, binding);
        throw failure;
    }

    RuntimeBridge installBootstrap() {
        synchronized (ownershipLock) {
            if (released) throw new IllegalStateException("Runtime already released");
            return AgentBridge.install(bridge);
        }
    }

    @Override
    public void close() throws IOException {
        // Another close may already own the module lock. Its completion hook releases resources.
        bridge.close();
    }

    private void releaseOwned() {
        AutoCloseable binding;
        synchronized (ownershipLock) {
            if (released) return;
            released = true;
            binding = gameBinding;
            gameBinding = null;
        }
        Throwable failure = null;
        try {
            failure = closeResource(failure, () -> AgentBridge.uninstall(bridge));
            if (binding != null) failure = closeResource(failure, binding);
            failure = closeResource(failure, classLoader::close);
        } finally {
            Runnable callback;
            synchronized (ownershipLock) {
                releaseFinished = true;
                callback = ownerCallback;
                ownerCallback = null;
            }
            if (callback != null) failure = closeResource(failure, callback::run);
        }
        if (failure instanceof RuntimeException problem) throw problem;
        if (failure instanceof Error problem) throw problem;
        if (failure != null) throw new IllegalStateException("Runtime resources did not close cleanly", failure);
    }

    private static Throwable closeResource(Throwable first, AutoCloseable action) {
        try {
            action.close();
        } catch (Throwable failure) {
            if (first == null) return failure;
            if (first != failure) first.addSuppressed(failure);
        }
        return first;
    }

    /**
     * Isolated game loaders do not always delegate arbitrary packages to
     * bootstrap. Keep one API identity while still exposing game classes to runtime.
     */
    private static final class BridgeParentClassLoader extends ClassLoader {
        private final ClassLoader gameLoader;
        private final ClassLoader payloadLoader;

        private BridgeParentClassLoader(ClassLoader gameLoader, ClassLoader payloadLoader) {
            super(null);
            this.gameLoader = gameLoader;
            this.payloadLoader = payloadLoader;
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.startsWith("com.blanoir.tempos.api.")) {
                return Class.forName(name, false, null);
            }
            if (name.startsWith("java.")
                    || name.startsWith("javax.")
                    || name.startsWith("jdk.")
                    || name.startsWith("sun.")) {
                try {
                    return Class.forName(name, false, null);
                } catch (ClassNotFoundException ignored) {
                    // Some platform modules are visible through the payload loader only.
                }
            }
            try {
                return Class.forName(name, false, gameLoader);
            } catch (ClassNotFoundException gameMiss) {
                try {
                    return Class.forName(name, false, payloadLoader);
                } catch (ClassNotFoundException payloadMiss) {
                    payloadMiss.addSuppressed(gameMiss);
                    throw payloadMiss;
                }
            }
        }
    }
}
