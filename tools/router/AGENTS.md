# Правила безопасности при работе с gemini-router

1. **Боевой процесс неприкасаем:** ЗАПРЕЩЕНО убивать процесс на порту `4000`, выполнять `pkill gemini-router` или перезаписывать бинарник `./gemini-router` в корне проекта. Через него прямо сейчас идёт твоя связь с пользователем.
2. **Тестирование только в песочнице:** Проверяй компиляцию и живые запросы строго через временный бинарник в `/tmp/gemini-router-test` и на тестовом порту `4001` (например: `PORT=4001 /tmp/gemini-router-test > /tmp/router-test.log 2>&1 &`). После проверки завершай только свой тестовый PID (`kill <PID>`).
3. **Обязательные тесты:** Перед завершением задачи всегда прогоняй `go test -v ./...` и убеждайся, что все тесты проходят (`PASS`).
4. **Выкат в прод делает только пользователь:** Не перезапускай основной роутер сам — в конце просто напиши, что изменения готовы к выкату через `./deploy.sh`.

## Orchestrator API (для параллельных агентов)

Базовый URL: `http://127.0.0.1:4000/api/orchestrator` (или порт тестового роутера).

- **Запуск агентов (с ожиданием ответа `?wait=true`):**
  ```bash
  curl -s -X POST "http://127.0.0.1:4000/api/orchestrator/runs?wait=true" \
    -H "Content-Type: application/json" \
    -d '{
      "title": "Parallel Agents",
      "count": 2,
      "model": "gemini-3.6-flash",
      "prompt": "Analyze code architecture"
    }'
  ```

- **Follow-up сообщение конкретному агенту:**
  ```bash
  curl -s -X POST "http://127.0.0.1:4000/api/orchestrator/runs/RUN_ID/agents/agent-1/message?wait=true" \
    -H "Content-Type: application/json" \
    -d '{"prompt": "Refine function implementation"}'
  ```

- **Отмена прогона / агента:**
  ```bash
  curl -s -X POST "http://127.0.0.1:4000/api/orchestrator/runs/RUN_ID/cancel"
  curl -s -X POST "http://127.0.0.1:4000/api/orchestrator/runs/RUN_ID/agents/agent-1/cancel"
  ```

