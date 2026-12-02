.PHONY: runReviewPython runReviewJava

runReviewPython:
	python3 python/matcher.py

runReviewJava:
	javac -d java/out $(shell find java/src java/test -name '*.java')
	java -cp java/out review.Main
