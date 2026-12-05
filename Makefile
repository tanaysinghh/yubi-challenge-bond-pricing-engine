IMAGE ?= bond-pricing-engine
PORT ?= 8080
STRESS_COUNT ?= 100000
MVNW ?= ./mvnw

.PHONY: run build image test stress-test bench serve stress clean

run: image
	mkdir -p out
	docker run --rm --user "$$(id -u):$$(id -g)" --mount "type=bind,source=$(CURDIR)/out,target=/app/out" $(IMAGE)

image:
	docker build -t $(IMAGE) .

build:
	$(MVNW) -B clean verify

test:
	$(MVNW) -B clean verify

stress-test:
	$(MVNW) -B clean verify -Pstress

bench:
	$(MVNW) -B verify -Pbench

serve: image
	docker run --rm -p $(PORT):8080 $(IMAGE) --spring.profiles.active=server

stress: build
	java -jar target/bond-pricing-engine-0.1.0.jar --spring.profiles.active=cli --generate=$(STRESS_COUNT) --output=data/stress-bonds.csv
	java -Xmx1g -jar target/bond-pricing-engine-0.1.0.jar --spring.profiles.active=cli --input=data/stress-bonds.csv --output-dir=out/stress

clean:
	$(MVNW) -B clean
	rm -rf out
