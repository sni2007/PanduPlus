
package com.panduplus.app.data

import kotlin.math.abs
import kotlin.math.sqrt

data class LsaObservation(
    val id: String,
    val coefficients: DoubleArray,
    val observed: Double,
    val weight: Double = 1.0
)

data class LsaResult(
    val adjustedParameters: DoubleArray,
    val residuals: DoubleArray,
    val redundancyNumbers: DoubleArray,
    val residualVariances: DoubleArray,
    val standardizedResiduals: DoubleArray,
    val cofactorMatrix: Array<DoubleArray>,
    val varianceFactor: Double,
    val sumWeightedSquares: Double,
    val degreesOfFreedom: Int
)

class LsaException(message: String) : Exception(message)

object LeastSquaresAdjustment {

    private const val EPSILON = 1e-12

    fun adjust(
        observations: List<LsaObservation>
    ): LsaResult {

        if (observations.isEmpty()) {
            throw LsaException("Tiada cerapan diberikan.")
        }

        val parameterCount = observations.first()
            .coefficients.size

        if (parameterCount == 0) {
            throw LsaException("Bilangan parameter mestilah lebih daripada sifar.")
        }

        if (observations.size <= parameterCount) {
            throw LsaException(
                "Cerapan tidak mencukupi. Bilangan cerapan mesti melebihi bilangan parameter."
            )
        }

        observations.forEachIndexed { index, obs ->

            if (obs.coefficients.size != parameterCount) {
                throw LsaException(
                    "Bilangan pekali tidak konsisten pada cerapan ${obs.id}."
                )
            }

            if (!obs.observed.isFinite()) {
                throw LsaException(
                    "Nilai cerapan tidak sah: ${obs.id}"
                )
            }

            if (!obs.weight.isFinite() || obs.weight <= 0.0) {
                throw LsaException(
                    "Weight mesti positif: ${obs.id}"
                )
            }

            if (obs.coefficients.any { !it.isFinite() }) {
                throw LsaException(
                    "Pekali tidak sah: ${obs.id}"
                )
            }
        }

        val n = observations.size
        val u = parameterCount

        val a = Array(n) { i ->
            observations[i].coefficients.copyOf()
        }

        val l = DoubleArray(n) { i ->
            observations[i].observed
        }

        val weights = DoubleArray(n) { i ->
            observations[i].weight
        }

        // Normal equation:
        // N = A' P A
        // U = A' P L

        val normalMatrix = Array(u) {
            DoubleArray(u)
        }

        val rightHandSide = DoubleArray(u)

        for (i in 0 until n) {
            for (j in 0 until u) {

                rightHandSide[j] +=
                    a[i][j] * weights[i] * l[i]

                for (k in 0 until u) {
                    normalMatrix[j][k] +=
                        a[i][j] * weights[i] * a[i][k]
                }
            }
        }

        // Qxx = inverse(A' P A)
        val qxx = inverse(normalMatrix)

        // x = Qxx * A' P L
        val x = multiply(qxx, rightHandSide)

        // Residual: v = A*x - L
        val residuals = DoubleArray(n)

        for (i in 0 until n) {
            var calculated = 0.0

            for (j in 0 until u) {
                calculated += a[i][j] * x[j]
            }

            residuals[i] = calculated - l[i]
        }

        // Weighted sum of squared residuals
        var weightedSquares = 0.0

        for (i in 0 until n) {
            weightedSquares +=
                weights[i] * residuals[i] * residuals[i]
        }

        val dof = n - u

        if (dof <= 0) {
            throw LsaException(
                "Degrees of freedom tidak mencukupi."
            )
        }

        val varianceFactor = weightedSquares / dof

        // Redundancy number:
        // r(i) = 1 - p(i) * a(i) * Qxx * a(i)'
        val redundancy = DoubleArray(n)

        // Diagonal residual cofactor:
        // qvv(i) = 1/p(i) - a(i) * Qxx * a(i)'
        val residualVariances = DoubleArray(n)

        // Standardized residual:
        // w(i) = v(i) / sqrt(sigma0^2 * qvv(i))
        val standardized = DoubleArray(n)

        for (i in 0 until n) {

            val row = a[i]

            val qContribution = quadraticForm(
                row,
                qxx
            )

            val qvv = (1.0 / weights[i]) - qContribution

            val redundancyNumber =
                1.0 - weights[i] * qContribution

            residualVariances[i] = qvv
            redundancy[i] = redundancyNumber

            standardized[i] = if (
                varianceFactor > EPSILON &&
                qvv > EPSILON
            ) {
                residuals[i] / sqrt(
                    varianceFactor * qvv
                )
            } else {
                0.0
            }
        }

        return LsaResult(
            adjustedParameters = x,
            residuals = residuals,
            redundancyNumbers = redundancy,
            residualVariances = residualVariances,
            standardizedResiduals = standardized,
            cofactorMatrix = qxx,
            varianceFactor = varianceFactor,
            sumWeightedSquares = weightedSquares,
            degreesOfFreedom = dof
        )
    }

    private fun quadraticForm(
        vector: DoubleArray,
        matrix: Array<DoubleArray>
    ): Double {

        val result = multiply(matrix, vector)

        var sum = 0.0

        for (i in vector.indices) {
            sum += vector[i] * result[i]
        }

        return sum
    }

    private fun multiply(
        matrix: Array<DoubleArray>,
        vector: DoubleArray
    ): DoubleArray {

        return DoubleArray(matrix.size) { i ->

            var sum = 0.0

            for (j in vector.indices) {
                sum += matrix[i][j] * vector[j]
            }

            sum
        }
    }

    private fun inverse(
        input: Array<DoubleArray>
    ): Array<DoubleArray> {

        val n = input.size

        if (input.any { it.size != n }) {
            throw LsaException(
                "Matriks mesti berbentuk segi empat sama."
            )
        }

        val matrix = Array(n) { i ->
            input[i].copyOf()
        }

        val result = Array(n) { i ->
            DoubleArray(n) { j ->
                if (i == j) 1.0 else 0.0
            }
        }

        for (column in 0 until n) {

            // Partial pivoting
            var pivotRow = column

            for (row in column + 1 until n) {
                if (
                    abs(matrix[row][column]) >
                    abs(matrix[pivotRow][column])
                ) {
                    pivotRow = row
                }
            }

            val pivot = matrix[pivotRow][column]

            if (!pivot.isFinite() || abs(pivot) < EPSILON) {
                throw LsaException(
                    "Matriks normal singular atau datum tidak mencukupi."
                )
            }

            // Swap rows
            if (pivotRow != column) {

                val tempMatrix = matrix[column]
                matrix[column] = matrix[pivotRow]
                matrix[pivotRow] = tempMatrix

                val tempResult = result[column]
                result[column] = result[pivotRow]
                result[pivotRow] = tempResult
            }

            // Normalize pivot row
            val divisor = matrix[column][column]

            for (j in 0 until n) {
                matrix[column][j] /= divisor
                result[column][j] /= divisor
            }

            // Eliminate other rows
            for (row in 0 until n) {

                if (row == column) continue

                val factor = matrix[row][column]

                for (j in 0 until n) {
                    matrix[row][j] -=
                        factor * matrix[column][j]

                    result[row][j] -=
                        factor * result[column][j]
                }
            }
        }

        return result
    }
}
