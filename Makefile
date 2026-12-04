SHELL := sh
DOCKER_BUILD_FLAGS ?=
IMAGE ?= yubi-challenge
RUN_SCALE ?= demo
JAVA_FLAGS ?= -Xms32m -Xmx384m -XX:+UseSerialGC -XX:ActiveProcessorCount=4
.PHONY: run run-full test bench lint serve
run-full: RUN_SCALE = full
run run-full:
	@mkdir -p out
	@start=$$(date +%s); docker build $(DOCKER_BUILD_FLAGS) -t $(IMAGE) .; status=$$?; built=$$(date +%s); if [ $$status -eq 0 ]; then host_dir=$$(pwd -W 2>/dev/null || pwd); MSYS_NO_PATHCONV=1 docker run --rm --network none --user "$$(id -u):$$(id -g)" -v "$$host_dir/out:/app/out" $(IMAGE) evaluate --scale $(RUN_SCALE); status=$$?; fi; end=$$(date +%s); printf '{"buildSeconds":%s,"runtimeSeconds":%s,"totalSeconds":%s}\n' $$((built-start)) $$((end-built)) $$((end-start)) > out/make-timings.json; echo "Build plus runtime seconds: $$((end-start))"; exit $$status
test:
	./mvnw -B --no-transfer-progress test
bench:
	./mvnw -B --no-transfer-progress package -DskipTests
	java $(JAVA_FLAGS) -jar src/cli/target/cli-1.0.0.jar evaluate --scale demo
	java $(JAVA_FLAGS) -jar src/cli/target/cli-1.0.0.jar bench
lint:
	./mvnw -B --no-transfer-progress -Plint spotless:check
serve:
	./mvnw -B --no-transfer-progress -Pservice package -DskipTests
	java $(JAVA_FLAGS) -jar src/service/target/service-1.0.0.jar
