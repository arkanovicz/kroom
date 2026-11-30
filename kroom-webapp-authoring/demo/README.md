# kroom-webapp-authoring-demo

The authoring stack as a thing you can click:

```bash
./gradlew :kroom-webapp-authoring-demo:run -Pport=8099
```

Log in on `localhost:8099/login` as `admin`, `editor` or `author`. The password is the name.

With Docker, and a mailbox on `:8025` that catches what the site sends:

```bash
KROOM_UID=$(id -u) KROOM_GID=$(id -g) docker compose -f kroom-webapp-authoring/demo/compose.yml up
```
