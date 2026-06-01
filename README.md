# mc-your-music

Use your own music in Minecraft.

## Requirements

- Java 25

If you use [mise](https://mise.jdx.dev/), install the configured Java version:

```shell
mise install
```

To activate the configured Java version automatically when entering the
repository, add this to `~/.zshrc` once and restart your shell:

```shell
eval "$(mise activate zsh)"
```

## Local development server

Keep the local development server inside the ignored `server/` directory:

```text
server/
├── paper.jar
└── plugins/
```

Download a Paper server JAR for Minecraft 26.1.2 or newer and save it as
`server/paper.jar`. Then build the plugin, deploy it, and start the local server
from the repository root:

```shell
./gradlew runServer
```

On the first launch, Paper creates `eula.txt` and exits. Read the EULA, set
`eula=true` in `server/eula.txt`, and run `./gradlew runServer` again. Connect
from Minecraft at `localhost:25565`.

## Development workflow

The `runServer` task builds the plugin and copies it to
`server/plugins/YourMusic.jar` before launching Paper with Java 25. After
changing code, enter `stop` in the Paper server console and run:

```shell
./gradlew runServer
```

Use a full server restart during development instead of a plugin reload command.

To build and deploy the plugin without launching Paper:

```shell
./gradlew build
```

To launch Paper directly as a fallback:

```shell
cd server
java -Xms1G -Xmx2G -jar paper.jar --nogui
```
