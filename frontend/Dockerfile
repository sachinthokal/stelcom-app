FROM nginx:alpine

# Custom NGINX Configuration
COPY nginx.conf /etc/nginx/conf.d/default.conf

# Copy all static assets & HTML to NGINX web root
COPY index.html /usr/share/nginx/html/index.html
COPY assets/ /usr/share/nginx/html/assets/

EXPOSE 80
CMD ["nginx", "-g", "daemon off;"]