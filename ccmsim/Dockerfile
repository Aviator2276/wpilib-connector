# Independent local distribution. No WPILib, vendor, browser or Coder dependency.
FROM ubuntu:26.04@sha256:a8417def3fc37c2d8cf513fe69ef871d415a45a27847779fae461c5047710edd AS build
RUN apt-get update && apt-get install -y --no-install-recommends openjdk-25-jdk-headless
WORKDIR /src
COPY ccmsim/src/ src/
COPY ccmsim/test/ test/
COPY ccmsim/package.sh ccmsim/test.sh ccmsim/SHA256SUMS ./
RUN --network=none bash package.sh /dist && bash test.sh /dist

FROM scratch
COPY --from=build /dist/ /
