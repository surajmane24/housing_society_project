package com.hsp.notification.api;

/** The operator command {@code rekey-data} (B-044): every stored push token is written again with the current key ({@code HSP_DATA_KEY}). */
public interface DeviceTokenKeys {

    /**
     * Counts only.
     *
     * @param changed    now have the current key
     * @param keyMissing stay as they are: this server does not have their key
     * @param keyWrong   stay as they are: the key with their number does not open them
     * @param inUse      still to do: something else was writing them at that moment
     */
    record Result(int changed, int keyMissing, int keyWrong, int inUse) {}

    /** Call it outside a transaction, as the operator. Safe to stop and to run again, also beside a running server. */
    Result renew();

    /** The number of the current key. */
    int currentKey();
}
