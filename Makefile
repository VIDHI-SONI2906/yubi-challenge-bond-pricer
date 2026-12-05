IMAGE ?= yubi-bond-pricer

.PHONY: run test local
# One command: builds the image (runs all tests), then prices the sample file + runs the benchmark.
run:
	docker build -t $(IMAGE) .
	docker run --rm $(IMAGE)

test:
	mvn -B -q test

local:
	mvn -B -q -DskipTests package
	java -jar target/bond-pricer.jar --input data/sample_bonds.csv --output out/results.csv --benchmark 200000
