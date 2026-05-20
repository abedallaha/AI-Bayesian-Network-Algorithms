# AI Bayesian Network Algorithms

This repository contains a Java implementation of Bayesian Network algorithms for an Artificial Intelligence algorithms assignment.

## Overview

The program reads a Bayesian Network from an XML file and answers queries from `input.txt`.
It supports three main operations:

1. **Bayes Ball** for conditional independence queries.
2. **Variable Elimination** for probabilistic inference.
3. **Network Reversal** for creating an equivalent Bayesian Network with reversed edges and recalculated CPTs.

## Implemented Algorithms

### 1. Bayes Ball

Checks whether two variables are conditionally independent given evidence.

Example query:

```text
B-E|J
```

This asks whether `B` and `E` are independent given `J`.

The output is:

```text
yes
```

or:

```text
no
```

### 2. Variable Elimination

Computes conditional probabilities using the Variable Elimination algorithm.

Example query:

```text
P(B=T|J=T,M=T) A-E
```

The variables after the query define the elimination order.

The output format is:

```text
probability,additions,multiplications
```

Example:

```text
0.28417,7,16
```

### 3. Network Reversal

The query:

```text
reverse
```

creates an equivalent Bayesian Network where the edges are reversed and the CPTs are recalculated.

The output is written in the same XML format as the input network.

## Input Format

The program reads from:

```text
input.txt
```

The first line must contain the XML file name of the Bayesian Network.

Example:

```text
alarm_net.xml
```

Each following line contains one query.

Example `input.txt`:

```text
alarm_net.xml
B-E|
B-E|J
P(B=T|J=T,M=T) A-E
P(B=T|J=T,M=T) E-A
P(J=T|B=T) A-E-M
P(J=T|B=T) M-E-A
reverse
```

## Output Format

The program writes all results to:

```text
output.txt
```

Each output line corresponds to one query from `input.txt`.

For Bayes Ball queries, the output is only:

```text
yes
```

or:

```text
no
```

For Variable Elimination queries, the output format is:

```text
probability,additions,multiplications
```

The probability is rounded to 5 digits after the decimal point.

For `reverse`, the output is the reversed Bayesian Network in XML format.

## Project Structure

```text
AI-Bayesian-Network-Algorithms/
├── Ex1.java
├── input.txt
├── alarm_net.xml
└── README.md
```

## Requirements

- Java 23.0.1
- No external libraries
- Default package only
- No GUI

## Compilation and Run

Compile the program:

```bash
javac *.java
```

Run the program:

```bash
java Ex1
```

The program expects `input.txt` and the XML network file to be in the same directory.

After running, the program creates:

```text
output.txt
```

## Notes

- The main class is `Ex1`.
- The program does not receive command-line arguments.
- All file paths are relative to the working directory.
- The implementation supports variables with more than two possible outcomes.

## Author

Abedalla Hamodi
