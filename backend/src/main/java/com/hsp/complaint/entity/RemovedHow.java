package com.hsp.complaint.entity;

/** Why a photo is gone. */
public enum RemovedHow {
    AUTHOR,
    COMMITTEE,
    /** 12 months after the complaint was closed. */
    RETENTION
}
