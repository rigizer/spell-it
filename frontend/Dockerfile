# npm run build 로 만든 build/ 를 담기만 하는 런타임 이미지.
# RUN 이 없어 x86 CI 에서도 에뮬레이션 없이 arm64 이미지를 만들 수 있다.
FROM nginx:alpine

COPY nginx/spellit.conf /etc/nginx/conf.d/default.conf
COPY build /usr/share/nginx/html

EXPOSE 80
