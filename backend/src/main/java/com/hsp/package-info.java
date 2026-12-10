/**
 * HSP backend root package.
 *
 * <p>Convention: shared code lives in {@code com.hsp.common}. Every feature gets its own package
 * {@code com.hsp.<feature>} with the sub-packages {@code controller, service, repository, dto, entity, mapper}.
 * A feature never touches another feature's {@code repository} package (enforced by ArchitectureRulesTest);
 * it calls the other feature's service instead.
 */
package com.hsp;
