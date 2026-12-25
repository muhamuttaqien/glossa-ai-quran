FROM node:24-slim
WORKDIR /app
COPY package.json ./
RUN npm install --omit=dev --ignore-scripts --no-audit --no-fund
COPY *.mjs ./
COPY assets/ assets/
USER node
CMD ["node","main.mjs"]
