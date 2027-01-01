package org.openstrap.detekt

import dev.detekt.api.Config
import dev.detekt.api.Entity
import dev.detekt.api.Finding
import dev.detekt.api.RequiresAnalysisApi
import dev.detekt.api.Rule
import org.jetbrains.kotlin.analysis.api.KaSession
import org.jetbrains.kotlin.analysis.api.analyze
import org.jetbrains.kotlin.analysis.api.types.KaClassType
import org.jetbrains.kotlin.analysis.api.types.KaFlexibleType
import org.jetbrains.kotlin.analysis.api.types.KaType
import org.jetbrains.kotlin.lexer.KtTokens
import org.jetbrains.kotlin.psi.KtArrayAccessExpression
import org.jetbrains.kotlin.psi.KtBinaryExpression
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtQualifiedExpression
import org.jetbrains.kotlin.psi.KtWhenConditionWithExpression
import org.jetbrains.kotlin.psi.KtWhenExpression

/**
 * A date of java.time compared with one of kotlinx-datetime. It compiles and is never equal, whatever the dates: the
 * database's rows use kotlinx-datetime's and the app java.time's, and one such line hid the strap's resting heart rate.
 * Lists, pairs and other types that hold dates count too, and so do looking one up in a map or list of the other, and
 * `a ?: b` with one of each, which is neither and finds nothing.
 *
 * <noncompliant>
 * rows.firstOrNull { it.day == today }
 * </noncompliant>
 *
 * <compliant>
 * rows.firstOrNull { it.day.toJavaLocalDate() == today }
 * </compliant>
 */
class MixedDateComparison(config: Config) :
    Rule(config, "Comparing a java.time date with a kotlinx-datetime one is never equal."),
    RequiresAnalysisApi {

    override fun visitBinaryExpression(expression: KtBinaryExpression) {
        super.visitBinaryExpression(expression)
        if (expression.operationToken in MIXING) check(expression, expression.left, expression.right)
    }

    override fun visitQualifiedExpression(expression: KtQualifiedExpression) {
        super.visitQualifiedExpression(expression)
        val call = expression.selectorExpression as? KtCallExpression ?: return
        val other = call.valueArguments.singleOrNull()?.getArgumentExpression()
        if (call.calleeExpression?.text in LOOKUPS) check(expression, expression.receiverExpression, other)
    }

    override fun visitArrayAccessExpression(expression: KtArrayAccessExpression) {
        super.visitArrayAccessExpression(expression)
        check(expression, expression.arrayExpression, expression.indexExpressions.singleOrNull())
    }

    override fun visitWhenExpression(expression: KtWhenExpression) {
        super.visitWhenExpression(expression)
        expression.entries.flatMap { it.conditions.toList() }.filterIsInstance<KtWhenConditionWithExpression>()
            .forEach { check(it.expression ?: return@forEach, expression.subjectExpression, it.expression) }
    }

    private fun check(at: KtExpression, left: KtExpression?, right: KtExpression?) {
        if (left == null || right == null) return
        val a = analyze(left) { families(left.expressionType) }
        val b = analyze(right) { families(right.expressionType) }
        if (a.isEmpty() || b.isEmpty() || a.any { it in b }) return
        report(Finding(Entity.from(at), "Never equal: one side is a java.time date, the other a kotlinx-datetime one. Convert one first."))
    }

    /** Whose dates [type] holds, itself or in its type arguments. */
    private fun KaSession.families(type: KaType?): Set<Family> {
        // What a Java call returns is a range from the type to its nullable one.
        val single = if (type is KaFlexibleType) type.lowerBound else type
        val known = single?.fullyExpandedType as? KaClassType ?: return emptySet()
        val own = Family.entries.filter { known.classId.packageFqName.asString() in it.packages }
        return own.toSet() + known.typeArguments.flatMap { families(it.type) }
    }

    private enum class Family(val packages: Set<String>) {
        Java(setOf("java.time")),
        Kotlin(setOf("kotlinx.datetime", "kotlin.time")),
    }

    private companion object {
        val MIXING = setOf(KtTokens.EQEQ, KtTokens.EXCLEQ, KtTokens.ELVIS, KtTokens.IN_KEYWORD, KtTokens.NOT_IN)
        val LOOKUPS = setOf("equals", "get", "getValue", "getOrDefault", "contains", "containsKey", "indexOf", "remove")
    }
}
