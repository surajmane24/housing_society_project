/**
 * The change of a login address (F-025 slice D, D-7): by the person himself with two proofs, by a Society Admin, by the operator. It joins
 * {@code people} (the one writer of the address and the sharing rules), {@code auth} (codes, sessions, the lock of a number) and the API of
 * {@code notification} (proofs and mails). Nothing depends on this module except {@code setup} (build rule).
 */
package com.hsp.account;
