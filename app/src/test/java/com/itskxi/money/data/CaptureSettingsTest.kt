package com.itskxi.money.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.itskxi.money.data.capture.CaptureAccounts
import com.itskxi.money.data.capture.CaptureApp
import com.itskxi.money.data.capture.CaptureApps
import com.itskxi.money.data.capture.CaptureSettings
import com.itskxi.money.data.capture.HeardUntil
import com.itskxi.money.data.capture.PaymentRuleStore
import com.itskxi.money.data.capture.PaymentSource
import com.itskxi.money.domain.PaymentRule
import com.itskxi.money.domain.RuleOutcome
import com.itskxi.money.domain.RuleResult
import com.itskxi.money.domain.WordPlace
import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/** What is set up for automatic payments, as a backup holds it. */
@RunWith(AndroidJUnit4::class)
class CaptureSettingsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private inner class Phone {
        val prefs = context.getSharedPreferences(UUID.randomUUID().toString(), Context.MODE_PRIVATE)!!
        val apps = CaptureApps(prefs, isUpdate = false)
        val rules = PaymentRuleStore(prefs)
        val accounts = CaptureAccounts(prefs)
        val settings = CaptureSettings(prefs, apps, rules, accounts)

        fun state() = listOf(apps.chosen.value, rules.rules.value, choices(accounts))

        /** As after the next start. */
        fun stored() = listOf(CaptureApps(prefs).chosen.value, PaymentRuleStore(prefs).rules.value, choices(CaptureAccounts(prefs)))
    }

    /** The apps and rules are in the same file. */
    private fun choices(accounts: CaptureAccounts) = accounts.chosen.value - setOf("chosen_apps", "payment_rules")

    private val bank = CaptureApp("com.example.bank", "Sample Bank")
    private val rule = PaymentRule("a", bank.packageName, "\u4ED8\u6B3E", RuleOutcome(RuleResult.EXPENSE, categoryId = "expense.food"), WordPlace(false, "to", ""), WordPlace(true, "", ""))

    private fun old() = Phone().apply {
        apps.add(bank)
        rules.save(rule)
        rules.save(PaymentRule("b", bank.packageName, "", RuleOutcome(RuleResult.IGNORE)))
        accounts.choose(PaymentSource.app(bank, "4321").key, "acc-1")
        accounts.choose(CaptureAccounts.OWN_BANK, "acc-2")
        accounts.setNotesPayees(true)
        accounts.setOwnName("ALEX SAMPLE")
    }

    private fun Phone.saved() = JSONObject(settings.save().toString())

    @Test
    fun aNewPhoneGetsEverythingButTheName() {
        val old = old()
        assertFalse("ALEX" in old.saved().toString())
        assertEquals(2, CaptureSettings.ruleCount(old.saved()))
        val fresh = Phone().also { it.settings.restore(old.saved()) }
        assertEquals(old.state().dropLast(1), fresh.state().dropLast(1))
        assertEquals(choices(old.accounts) - CaptureAccounts.OWN_NAME, choices(fresh.accounts))
        assertTrue(fresh.accounts.notesPayees)
        assertEquals(fresh.state(), fresh.stored())
    }

    @Test
    fun whatWasSetUpBeforeIsReplacedAndTheNameStays() {
        val phone = Phone().apply {
            apps.add(CaptureApp("com.example.other", "Other"))
            rules.save(PaymentRule("x", "com.example.other", "paid", RuleOutcome(RuleResult.EXPENSE)))
            accounts.choose(PaymentSource.app(CaptureApp("com.example.other", "Other")).key, "gone")
            accounts.setOwnName("MEI")
        }
        phone.settings.restore(old().saved())
        assertEquals(listOf(bank), phone.apps.chosen.value)
        assertEquals(listOf("a", "b"), phone.rules.rules.value.own.map { it.id })
        assertEquals(setOf("app:com.example.bank:4321", CaptureAccounts.OWN_BANK, CaptureAccounts.NOTE_PAYEES, CaptureAccounts.OWN_NAME), (phone.state().last() as Map<*, *>).keys)
        assertTrue(phone.accounts.isOwner("Mei"))
        assertEquals(phone.state(), phone.stored())
    }

    @Test
    fun whatCannotBeReadChangesNothing() {
        val phone = old()
        val before = phone.state()
        val broken = JSONObject(old().saved().toString()).apply { getJSONObject("rules").getJSONArray("own").getJSONObject(0).put("result", "SOMETHING NEW") }
        assertNull(CaptureSettings.ruleCount(broken))
        assertThrows(IllegalArgumentException::class.java) { phone.settings.restore(broken) }
        assertThrows(JSONException::class.java) { phone.settings.restore(JSONObject()) }
        assertEquals(before, phone.state())
        // Settings that are none of these cannot come in through a file.
        val more = old().saved().apply { getJSONObject("accounts").put("own_name", "SOMEBODY").put("payment_rules", "x") }
        phone.settings.restore(more)
        assertEquals(before, phone.state())
    }

    @Test
    fun aPhoneWithoutAnythingSavesNothing() = assertNull(Phone().settings.save())

    @Test
    fun onlyWhatCameAfterTheLastOneWasMissed() {
        val prefs = Phone().prefs
        val heard = HeardUntil(prefs)
        assertFalse(heard.missed(100))
        heard.start(50)
        heard.start(500)
        assertTrue(heard.missed(100))
        heard.heard(100)
        heard.heard(80)
        assertEquals(listOf(false, false, true), listOf(80L, 100L, 101L).map(HeardUntil(prefs)::missed))
    }
}
