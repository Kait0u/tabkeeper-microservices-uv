# RabbitMQ definitions

`definitions.json` contains local account hashes and is intentionally ignored by Git.

To create it:

1. Copy `definitions.example.json` to `definitions.json`.
2. Generate a hash of each password with RabbitMQ's `hash_password` command, for example
   `docker run --rm rabbitmq rabbitmqctl hash_password '<password>'`.
3. Replace the two `REPLACE_WITH_GENERATED_HASH` values in the new file: the first (`tabkeeper-app`)
   with the hash of `RABBITMQ_APP_PASSWORD`, the second (`tabkeeper`) with the hash of
   `RABBITMQ_PASSWORD`.
4. Keep both passwords in `.env`, which is also ignored by Git.

RabbitMQ imports the definitions through `rabbitmq.conf`. An already initialized broker
requires an explicit definitions import. Boot-time import does not overwrite existing data.
