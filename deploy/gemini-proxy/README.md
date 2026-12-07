# Прокси для Gemini

Google не принимает запросы к Gemini API из России, а демо-сервер стоит в Москве
(ответ `400 FAILED_PRECONDITION: User location is not supported`). Поэтому бэкенд
обращается к Gemini через прокси, адрес которого задаётся переменной `GEMINI_BASE_URL`
в `~/bis-project/.env`. Ключ идёт в заголовке `x-goog-api-key`, прокси его не хранит.

## Вариант 1. Cloudflare Worker (нужен свой домен в Cloudflare)

Адреса `*.workers.dev` из России заблокированы, поэтому Worker вешается на свой домен.

1. Cloudflare → Workers & Pages → Create → Worker → Deploy, затем Edit code.
2. Вставить содержимое `worker.js` и нажать Deploy.
3. Settings → Domains & Routes → Add → Custom domain, например `gemini.<ваш-домен>`.
4. На сервере в `.env`: `GEMINI_BASE_URL=https://gemini.<ваш-домен>`, затем `docker compose up -d`.

## Вариант 2. Vercel (без своего домена, `*.vercel.app` из России открывается)

Сейчас демо-сервер ходит через `https://bis-gemini-proxy.vercel.app` (проект `bis-gemini-proxy`).
Модель `gemini-flash-lite-latest`: полная Flash на бесплатном тарифе часто отвечает `503 UNAVAILABLE`.

1. Создать репозиторий с одним файлом `vercel.json` из папки `vercel/` (или загрузить
   папку через `npx vercel deploy --prod`).
2. Импортировать его в Vercel (Add New → Project), без настроек, Deploy.
3. На сервере в `.env`: `GEMINI_BASE_URL=https://<проект>.vercel.app`, затем `docker compose up -d`.

## Проверка

После `docker compose up -d` задайте вопрос в «AI тренер». Под ответом должно быть
«Ответ ИИ». Если снова быстрый ответ, причина видна в логе:
`docker compose logs app | grep "Assistant model failed"`.
