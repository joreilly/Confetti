# What the graphql service runs on: BuildImageTaskAction.kt builds this, then adds the service.
FROM azul/zulu-openjdk:25

# To draw the shared session links' pictures (livery/link-images): libGL, which Skia's library
# links to and never calls here, and fonts for the scripts and emoji a talk's title may use.
RUN apt-get update -qq \
 && apt-get install -y -qq --no-install-recommends libgl1 fonts-noto-core fonts-noto-cjk fonts-noto-color-emoji \
 && rm -rf /var/lib/apt/lists/*
