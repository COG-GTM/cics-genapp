ROOT := $(abspath ..)
BUILD := $(abspath parity/build)
BASE_SRC := $(ROOT)/base/src
COBC := cobc
COBFLAGS := -std=ibm -fbinary-truncate

.PHONY: setup inventory order-check test verify-reference verify clean

setup: $(BUILD)/airdrv $(BUILD)/lgacus01.o $(BUILD)/lgacdb01.o
	@python3 parity/fixtures/generate.py
	@printf 'Airlift setup complete\n'

$(BUILD):
	mkdir -p "$@"

$(BUILD)/lgapol01.cbl: $(BASE_SRC)/lgapol01.cbl parity/cobol/precics.py | $(BUILD)
	python3 parity/cobol/precics.py "$<" "$@" --base-src "$(BASE_SRC)"
$(BUILD)/lgapdb01.cbl: $(BASE_SRC)/lgapdb01.cbl parity/cobol/precics.py | $(BUILD)
	python3 parity/cobol/precics.py "$<" "$@" --base-src "$(BASE_SRC)"
$(BUILD)/lgacus01.cbl: $(BASE_SRC)/lgacus01.cbl parity/cobol/precics.py | $(BUILD)
	python3 parity/cobol/precics.py "$<" "$@" --base-src "$(BASE_SRC)"
$(BUILD)/lgacdb01.cbl: $(BASE_SRC)/lgacdb01.cbl parity/cobol/precics.py | $(BUILD)
	python3 parity/cobol/precics.py "$<" "$@" --base-src "$(BASE_SRC)"
$(BUILD)/airdrv.cbl: parity/cobol/driver/airdrv.cbl parity/cobol/precics.py | $(BUILD)
	python3 parity/cobol/precics.py "$<" "$@" --base-src "$(BASE_SRC)" --driver

$(BUILD)/lgapol01.o: $(BUILD)/lgapol01.cbl
	$(COBC) -c $(COBFLAGS) -o "$@" "$<"
$(BUILD)/lgapdb01.o: $(BUILD)/lgapdb01.cbl
	$(COBC) -c $(COBFLAGS) -o "$@" "$<"
$(BUILD)/lgacus01.o: $(BUILD)/lgacus01.cbl
	$(COBC) -c $(COBFLAGS) -o "$@" "$<"
$(BUILD)/lgacdb01.o: $(BUILD)/lgacdb01.cbl
	$(COBC) -c $(COBFLAGS) -o "$@" "$<"
$(BUILD)/shim.o: parity/cobol/shim/shim.c | $(BUILD)
	gcc -std=c11 -Wall -Wextra -c "$<" -o "$@"
$(BUILD)/airdrv.o: $(BUILD)/airdrv.cbl $(BUILD)/lgapol01.cbl
	$(COBC) -c $(COBFLAGS) -o "$@" "$<"
$(BUILD)/airdrv: $(BUILD)/airdrv.o $(BUILD)/lgapol01.o $(BUILD)/lgapdb01.o $(BUILD)/shim.o
	$(COBC) $(COBFLAGS) -x -o "$@" "$(BUILD)/airdrv.cbl" \
		"$(BUILD)/lgapol01.o" "$(BUILD)/lgapdb01.o" "$(BUILD)/shim.o"

inventory:
	python3 tools/inventory.py

order-check: $(BUILD)/airdrv
	@python3 parity/order_check.py

test:
	mvn -q -f mirror/pom.xml verify
verify-reference:
	@echo 'reference harness is deferred to the Java handoff'
verify:
	$(MAKE) setup
	@cd "$(BUILD)" && AIRLIFT_OUTPUT="$(BUILD)/cobol-output.tsv" ./airdrv
	mvn -q -f mirror/pom.xml -DskipTests exec:java \
		-Dexec.mainClass=com.coggtm.airlift.mirror.MirrorCli \
		-Dexec.args="$(BUILD)/airlift-fixtures.dat $(BUILD)/java-output.tsv"
	python3 parity/diff.py "$(BUILD)/cobol-output.tsv" "$(BUILD)/java-output.tsv"
clean:
	rm -rf "$(BUILD)"
