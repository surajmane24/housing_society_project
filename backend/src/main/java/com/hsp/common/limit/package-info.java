/**
 * "At most N times in a time" for one person or one society: {@link com.hsp.common.limit.ActionLimiter} with one {@link com.hsp.common.limit.ActionLimit} per kind
 * of action (F-025 design 5.9); the rows are in {@code action_attempt}. For a whole address: {@link com.hsp.common.limit.RequestLimit} on the controller method.
 */
package com.hsp.common.limit;
