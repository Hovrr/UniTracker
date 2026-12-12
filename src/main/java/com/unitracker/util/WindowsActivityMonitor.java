package com.unitracker.util;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.ByteOrder;
import java.util.Locale;

/**
 * Windows activity probe built on the Java 25 Foreign Function and Memory API.
 *
 * <p>No JNA, no JNI and no new dependency: {@code java.lang.foreign} is part of
 * the JDK. Two Win32 calls per second is the entire cost, and sampling runs on
 * a background thread owned by the caller.
 *
 * <p>All handles are resolved once. If user32 or kernel32 cannot be loaded the
 * probe reports {@link #available()} false and every sample is
 * {@link ActivitySnapshot#unknown()}, so the caller can simply not start the
 * poller instead of having to special-case a non-Windows or broken host.
 */
public final class WindowsActivityMonitor implements ActivityMonitor {

    private static final int PROCESS_QUERY_LIMITED_INFORMATION = 0x1000;
    private static final int MAX_PATH_CHARS = 1024;
    private static final int MAX_TITLE_CHARS = 512;

    /** Win32 WCHAR is UTF-16 little-endian. */
    private static final ValueLayout.OfChar WCHAR =
            ValueLayout.JAVA_CHAR_UNALIGNED.withOrder(ByteOrder.LITTLE_ENDIAN);

    private final Arena arena;
    private final boolean available;
    private final MethodHandle getLastInputInfo;
    private final MethodHandle getTickCount;
    private final MethodHandle getForegroundWindow;
    private final MethodHandle getWindowThreadProcessId;
    private final MethodHandle openProcess;
    private final MethodHandle queryFullProcessImageName;
    private final MethodHandle getWindowText;
    private final MethodHandle closeHandle;

    public WindowsActivityMonitor() {
        this.arena = Arena.ofShared();

        MethodHandle lastInput = null;
        MethodHandle tickCount = null;
        MethodHandle foreground = null;
        MethodHandle threadProcess = null;
        MethodHandle open = null;
        MethodHandle queryName = null;
        MethodHandle windowText = null;
        MethodHandle close = null;
        boolean ready = false;

        try {
            if (isWindows()) {
                Linker linker = Linker.nativeLinker();
                SymbolLookup user32 = SymbolLookup.libraryLookup("user32", arena);
                SymbolLookup kernel32 = SymbolLookup.libraryLookup("kernel32", arena);

                lastInput = linker.downcallHandle(
                        user32.find("GetLastInputInfo").orElseThrow(),
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                tickCount = linker.downcallHandle(
                        kernel32.find("GetTickCount").orElseThrow(),
                        FunctionDescriptor.of(ValueLayout.JAVA_INT));
                foreground = linker.downcallHandle(
                        user32.find("GetForegroundWindow").orElseThrow(),
                        FunctionDescriptor.of(ValueLayout.ADDRESS));
                threadProcess = linker.downcallHandle(
                        user32.find("GetWindowThreadProcessId").orElseThrow(),
                        FunctionDescriptor.of(ValueLayout.JAVA_INT,
                                ValueLayout.ADDRESS, ValueLayout.ADDRESS));
                open = linker.downcallHandle(
                        kernel32.find("OpenProcess").orElseThrow(),
                        FunctionDescriptor.of(ValueLayout.ADDRESS,
                                ValueLayout.JAVA_INT, ValueLayout.JAVA_INT,
                                ValueLayout.JAVA_INT));
                queryName = linker.downcallHandle(
                        kernel32.find("QueryFullProcessImageNameW").orElseThrow(),
                        FunctionDescriptor.of(ValueLayout.JAVA_INT,
                                ValueLayout.ADDRESS, ValueLayout.JAVA_INT,
                                ValueLayout.ADDRESS, ValueLayout.ADDRESS));
                windowText = linker.downcallHandle(
                        user32.find("GetWindowTextW").orElseThrow(),
                        FunctionDescriptor.of(ValueLayout.JAVA_INT,
                                ValueLayout.ADDRESS, ValueLayout.ADDRESS,
                                ValueLayout.JAVA_INT));
                close = linker.downcallHandle(
                        kernel32.find("CloseHandle").orElseThrow(),
                        FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS));
                ready = true;
            }
        } catch (Throwable failure) {
            System.err.println("[WindowsActivityMonitor] Native probe unavailable: "
                    + failure.getMessage());
        }

        this.getLastInputInfo = lastInput;
        this.getTickCount = tickCount;
        this.getForegroundWindow = foreground;
        this.getWindowThreadProcessId = threadProcess;
        this.openProcess = open;
        this.queryFullProcessImageName = queryName;
        this.getWindowText = windowText;
        this.closeHandle = close;
        this.available = ready;
    }

    @Override
    public boolean available() {
        return available;
    }

    @Override
    public ActivitySnapshot sample() {
        if (!available) {
            return ActivitySnapshot.unknown();
        }
        try (Arena local = Arena.ofConfined()) {
            long idleSeconds = 0;
            MemorySegment info = local.allocate(8);
            info.set(ValueLayout.JAVA_INT, 0, 8);
            int infoOk = (int) getLastInputInfo.invokeExact(info);
            if (infoOk != 0) {
                long lastInput = Integer.toUnsignedLong(info.get(ValueLayout.JAVA_INT, 4));
                long now = Integer.toUnsignedLong((int) getTickCount.invokeExact());
                // DWORD subtraction is wrap-safe when masked to 32 bits.
                idleSeconds = ((now - lastInput) & 0xFFFFFFFFL) / 1000L;
            }

            String process = "";
            String title = "";
            MemorySegment hwnd = (MemorySegment) getForegroundWindow.invokeExact();
            if (!hwnd.equals(MemorySegment.NULL)) {
                MemorySegment pidSegment = local.allocate(ValueLayout.JAVA_INT);
                getWindowThreadProcessId.invokeExact(hwnd, pidSegment);
                int pid = pidSegment.get(ValueLayout.JAVA_INT, 0);

                MemorySegment handle = (MemorySegment) openProcess.invokeExact(
                        PROCESS_QUERY_LIMITED_INFORMATION, 0, pid);
                if (!handle.equals(MemorySegment.NULL)) {
                    try {
                        MemorySegment pathBuffer = local.allocate(MAX_PATH_CHARS * 2L);
                        MemorySegment size = local.allocate(ValueLayout.JAVA_INT);
                        size.set(ValueLayout.JAVA_INT, 0, MAX_PATH_CHARS);
                        int nameOk = (int) queryFullProcessImageName.invokeExact(
                                handle, 0, pathBuffer, size);
                        if (nameOk != 0) {
                            process = baseName(readWide(pathBuffer,
                                    size.get(ValueLayout.JAVA_INT, 0)));
                        }
                    } finally {
                        closeHandle.invokeExact(handle);
                    }
                }

                MemorySegment titleBuffer = local.allocate(MAX_TITLE_CHARS * 2L);
                int titleChars = (int) getWindowText.invokeExact(
                        hwnd, titleBuffer, MAX_TITLE_CHARS);
                title = readWide(titleBuffer, titleChars);
            }
            return new ActivitySnapshot(idleSeconds, process, title);
        } catch (Throwable failure) {
            return ActivitySnapshot.unknown();
        }
    }

    @Override
    public void close() {
        arena.close();
    }

    private static String readWide(MemorySegment segment, int chars) {
        StringBuilder text = new StringBuilder(Math.max(0, chars));
        for (int i = 0; i < chars; i++) {
            char c = segment.get(WCHAR, i * 2L);
            if (c == 0) break;
            text.append(c);
        }
        return text.toString();
    }

    private static String baseName(String path) {
        int cut = Math.max(path.lastIndexOf('\\'), path.lastIndexOf('/'));
        return cut >= 0 ? path.substring(cut + 1) : path;
    }

    private static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
    }
}
