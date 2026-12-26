/**
 * `@hsp/shared/links`: the filters a list takes from its address. An entry of its own, not part of `@hsp/shared/list`: the pages of the web app
 * read the address on the server, and `list` holds hooks, which Next.js refuses there.
 */
export * from './pickFilters';
export * from './linkFilters';
