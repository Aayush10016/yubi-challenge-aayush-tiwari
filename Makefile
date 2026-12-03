SHELL := sh
DOCKER_BUILD_FLAGS ?=
.PHONY: run run-full test bench lint serve
run:
	@mkdir -p out
	@start=$$(date +%s); docker build $(DOCKER_BUILD_FLAGS) -t yubi-challenge .; status=$$?; built=$$(date +%s); if [ $$status -eq 0 ]; then host_dir=$$(pwd -W 2>/dev/null || pwd); MSYS_NO_PATHCONV=1 docker run --rm --network none --user "$$(id -u):$$(id -g)" -v "$$host_dir/out:/app/out" yubi-challenge; status=$$?; fi; end=$$(date +%s); printf '{"buildSeconds":%s,"runtimeSeconds":%s,"totalSeconds":%s}\n' $$((built-start)) $$((end-built)) $$((end-start)) > out/make-timings.json; echo "Build plus runtime seconds: $$((end-start))"; exit $$status
run-full:
	docker build -t yubi-challenge .
	docker run --rm -v "$$(pwd)/out:/app/out" yubi-challenge evaluate --scale full
test:
	./mvnw -B --no-transfer-progress test
bench:
	./mvnw -B --no-transfer-progress package -DskipTests
	java -jar src/cli/target/cli-1.0.0.jar evaluate --scale demo
	java -jar src/cli/target/cli-1.0.0.jar bench
lint:
	./mvnw -B --no-transfer-progress -Plint spotless:check
serve:
	./mvnw -B --no-transfer-progress -Pservice package -DskipTests
	java -jar src/service/target/service-1.0.0.jar
