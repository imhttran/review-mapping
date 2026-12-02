.PHONY: runReviewPython runReviewJava testPython testJava

runReviewPython:
	python3 python/matcher.py

testPython:
	python3 python/test_matcher.py

runReviewJava:
	javac -d java/out $(shell find java/src java/test -name '*.java')
	java -cp java/out review.Main

JAVA_TESTS := $(subst /,.,$(patsubst java/test/%.java,%,$(shell find java/test -name '*Test.java')))

testJava:
	python3 python/matcher.py
	javac -d java/out $(shell find java/src java/test -name '*.java')
	for t in $(JAVA_TESTS); do java -cp java/out $$t || exit 1; done
