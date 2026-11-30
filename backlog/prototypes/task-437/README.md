# TASK-437: bounded Docker configuration experiment

This is a **design probe, not a deployable integration or a Prefab feature**. It uses the real
`examples/showcase-inmemory/pom.xml` variant's declared PostgreSQL and Kafka dependencies as a
representative application. That variant's *test-scoped* in-memory run is distinct from a
persistent Docker deployment. Both fixtures assume an externally built application image; the
`spike-placeholder` tag deliberately does not exist. Do not start it.

- `enterprise.yml` proposes only the application container, attached to an existing network and
  configured to use existing PostgreSQL, Kafka and a secret by **reference**.
- `mixed.yml` adds an application-owned PostgreSQL container, isolated on a private network
  with a persistent volume, while reusing the existing network, Kafka and secret. Neither
  fixture manages the referenced network or secret. Access to the external Kafka endpoint
  through the enterprise network is an unverified assumption.

On a host with Docker Stack's static configuration parser:

```powershell
docker stack config -c backlog\prototypes\task-437\enterprise.yml
docker stack config -c backlog\prototypes\task-437\mixed.yml
```

These commands only parse/merge configuration; they do not pull images, deploy containers,
validate external references or prove that Docker Compose accepts the same file. On a host
with Compose installed, separately validate with `docker compose -f <file> config` before use.
**Do not** run `docker stack deploy`, `docker compose up`, or any test that pulls/starts an
image outside the permitted registry. Docker Stack and Docker Compose are different
execution models; passing Stack's parser does not verify Compose behavior.

The secret reference deliberately has no value in source. Spring Boot's
[`configtree:` import](https://docs.spring.io/spring-boot/reference/features/external-config.html)
maps the mounted file `spring.datasource.password` to that property. Docker Compose
secrets are [file mounts, not encrypted-at-rest secret storage](https://docs.docker.com/compose/how-tos/use-secrets/).
This probe does **not** create that external secret, a safe local secret lifecycle,
an image, a compatible Kafka security configuration, an ingress or a healthy running
application. Do not treat it as meeting TASK-437 acceptance criterion #7.
