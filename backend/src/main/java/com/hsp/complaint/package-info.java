/**
 * Complaints of residents (F-009): raising, the two views, the work of the committee. Who may see a complaint, and in which view, is decided in
 * one place, {@code ComplaintVisibility}. The raiser gets the {@code Resident...} types, a handler the {@code Handler...} types; the two
 * families have no common parent, and a resident answer is never built from the full timeline (guard rails {@code COMPLAINT_...}). The module
 * uses nothing of billing, expenses or notices.
 */
package com.hsp.complaint;
