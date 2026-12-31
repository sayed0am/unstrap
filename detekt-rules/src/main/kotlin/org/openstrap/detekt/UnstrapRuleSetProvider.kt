package org.openstrap.detekt

import dev.detekt.api.RuleSet
import dev.detekt.api.RuleSetId
import dev.detekt.api.RuleSetProvider

/** The rules of this repository, `unstrap` in config/detekt-app.yml. */
class UnstrapRuleSetProvider : RuleSetProvider {
    override val ruleSetId = RuleSetId("unstrap")

    override fun instance() = RuleSet(ruleSetId, listOf(::MixedDateComparison))
}
