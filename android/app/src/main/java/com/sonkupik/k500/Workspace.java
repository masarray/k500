package com.sonkupik.k500;

import java.util.function.Function;

/** A local editor exists before BLE discovery and survives transport failure.
 * Only a complete device readback is allowed to replace it on synchronization.
 * All calls are owned by the UI looper; no locks, waits or I/O. */
final class Workspace {
    private byte[] memory,donor;
    private boolean synchronizedDevice;
    private int generation;
    int generation(){return generation;}
    void preview(byte[] file) { replace(State.preview(file)); donor=file.clone(); synchronizedDevice=false; }
    void adopt(byte[] image) { replace(image); donor=null; synchronizedDevice=true; }
    byte[] exportPreview(){return donor==null?null:State.exportPreview(donor,memory);}
    private void replace(byte[] image) {
        if(image.length!=Protocol.MEMORY)throw new IllegalArgumentException("Invalid memory image");
        memory=image.clone();generation++;
    }
    void detach(){if(synchronizedDevice)generation++;synchronizedDevice=false;}
    boolean synced(){return synchronizedDevice;}
    boolean hasPreview(){return donor!=null;}
    byte[] state(){return memory;}
    // Local-only preset fields must never enter the live command pipeline.
    boolean editLocal(java.util.function.Consumer<byte[]> change) {
        if(memory==null||synchronizedDevice)return false;
        byte[] next=memory.clone();change.accept(next);memory=next;return true;
    }
    byte[] edit(Function<byte[],byte[]> command) {
        if(memory==null)return null;
        byte[] next=memory.clone();
        byte[] frame=command.apply(next);
        if(frame==null)return null;
        memory=next;
        return frame;
    }
}
