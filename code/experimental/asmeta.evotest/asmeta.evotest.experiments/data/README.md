# Experimental Data Overview

This folder contains datasets and experimental outputs used across several papers and a thesis.  
Below is a brief description of each directory and the experiments they correspond to.

---

## Directory Summary

### `thesis-evoavalla-maffeis/`
Experiments for the thesis **"EvoAvalla: Generazione di Scenari Astratti per Asmeta mediante Trasformazioni di codice e Generazione di Test JUnit"**  
(student: Isaac Maffeis).  
The exact code used to reproduce these results (with the same structure) is no longer available.

### `ase-25-exp-OLD/`
Experiments for the paper **"Exploiting Unit Test Generators for Code to Generate Abstract Tests for Models"**,  
submitted to ASE 2025 and rejected.  
Includes results and the JARs/scripts needed to reproduce the experiments.  
See the contained `README.md` for additional details.

### `fm-short-26-exp/`
Experiments for the short paper **"Evaluating the Practical Impact of Parallelism in Asmeta"**,  
rejected at FM 2026, later accepted to ABZ 2026.  
Contains all outputs, configuration files, and the required JARs/scripts to fully rerun the experiments.

### `icst-26-exp-OLD/` and `icst-27-exp/`
Experiments for the paper **"Generating Abstract Tests for Asmeta Models by Using Code Transformations and EvoSuite"**,  
rejected at ICST 2026 and submitted to ICST 2027.
Contain the `experiments-runner.jar` to be used to replicate the experiments, the results and the Python notebooks used to analyze the data in `data.csv`.
For `icst-27-exp`, the experiments were also rerun with a newer version of EvoSuite (1.2.0), which requires two additional dependencies in the root directory of the run:
`commons-collections4-4.4.jar` and `javatuples-3.0.jar`. 


### `nfm-26-exp/` and `nfm-26-SI-exp/`
Experiments for **"Evaluating coverage and fault detection capability of scenarios for the validation of Asmeta specifications"**,  
accepted at NFM 2026 and extended for a Special Issue: **"Does Increasing Scenario Coverage Improve Fault Detection in ASMETA Specifications?"**.  
`nfm-26-exp/` also contains the `experiments-runner.jar` to be used to replicate the experiments.
`nfm-26-SI-exp/` contains only results. To replicate these experiments, use the JARs and scripts located in the base folder `data/` and the python scripts in `scripts`.
To run the full pipeline, it is possible to use `scripts/run_pipeline.py`. `scripts/parallel_analysis.py` allows to analyze multiple test suites in parallel,
 while `scripts/random_check_removal.py` can be used to randomly remove check commands from an existing test suites using an optimized one as a reference.

---

## Reproduction Notes

- If a directory includes its own JARs/scripts, you may reproduce the experiments directly from that folder.  
- If not, use the JARs and scripts provided in the base folder `data/`.  
- To run EvoAvalla configured to genrate scenarios with pick, an ad-hoc version of EvoSuite 1.2.0 is needed, which requires two additional dependencies in the root directory of the run:
`commons-collections4-4.4.jar` and `javatuples-3.0.jar`. 
- All result files (`.csv`, `.xlsx`, `.zip`, etc.) correspond either to the final outputs referenced in their respective papers or to WIP snapshots for submissions still in preparation.
