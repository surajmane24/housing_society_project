# Packs the stand-alone output of "HSP_WEB_STANDALONE=1 pnpm --filter @hsp/web build"; nothing is built here. Context: web/.next
FROM node:24.24.0-slim
WORKDIR /app
COPY standalone ./
COPY static ./web/.next/static
USER node
ENV NODE_ENV=production HOSTNAME=0.0.0.0 PORT=3000
EXPOSE 3000
CMD ["node", "web/server.js"]
