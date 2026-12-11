# Buduje raport: najpierw diagramy PlantUML (SVG -> PDF), potem LaTeX.
#
#   make          zbuduj main.pdf
#   make figures  tylko diagramy
#   make clean    usuń pliki pomocnicze i wygenerowane diagramy

PUML_SOURCES := $(filter-out figures/include/%,$(wildcard figures/*.puml))
FIGURE_PDFS  := $(patsubst figures/%.puml,figures/generated/%.pdf,$(PUML_SOURCES))
CHAPTERS     := $(wildcard chapters/*.tex)

.PHONY: all figures clean

all: main.pdf

figures: $(FIGURE_PDFS)

# Każdy diagram: PlantUML tworzy SVG, rsvg-convert zamienia go na wektorowy PDF.
figures/generated/%.pdf: figures/%.puml figures/include/style.puml
	@mkdir -p figures/generated
	plantuml -tsvg -o generated $<
	rsvg-convert -f pdf -o $@ figures/generated/$*.svg

main.pdf: main.tex report-style.sty report-resources.tex $(CHAPTERS) $(FIGURE_PDFS)
	latexmk -pdf -interaction=nonstopmode main.tex

clean:
	latexmk -C
	rm -rf figures/generated
