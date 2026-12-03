.PHONY: run run-full test bench lint serve
run:
	@mkdir -p out
	@start=$$(date +%s); docker build -t yubi-challenge . && docker run --rm -v "$$(pwd)/out:/app/out" yubi-challenge; status=$$?; end=$$(date +%s); echo "Cold/build plus runtime seconds: $$((end-start))"; exit $$status
run-full:
	docker build -t yubi-challenge .
	docker run --rm -v "$$(pwd)/out:/app/out" yubi-challenge evaluate --scale full
test:
	./mvnw -B --no-transfer-progress test
bench:
	./mvnw -B --no-transfer-progress package -DskipTests
	java -jar src/cli/target/cli-1.0.0.jar evaluate --scale full
lint:
	./mvnw -B --no-transfer-progress spotless:check
serve:
	./mvnw -B --no-transfer-progress -Pservice package -DskipTests
	java -jar src/service/target/service-1.0.0.jar
