package com.chintu.assistant.calls;

import android.os.ParcelFileDescriptor;

// The whole of what runs with Shizuku's access. It moves call audio and can do nothing else.
interface ICallBridge {
    void destroy() = 16777114; // The number Shizuku uses to end the process.

    // Null when this phone lets call audio be reached, otherwise why not.
    String check() = 1;

    // Writes the caller's voice into one pipe and plays what arrives on the other into the call.
    // Both are 16 kHz mono 16-bit sound. Null when started, otherwise why not.
    String open(in ParcelFileDescriptor caller, in ParcelFileDescriptor voice) = 2;

    void close() = 3;
}
