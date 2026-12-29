package com.rez.notif.classify

import org.junit.Assert.assertEquals
import org.junit.Test

class AccountOrderTest {
    private val a = Ledger.Balance("bank:1", 300, 0)
    private val b = Ledger.Balance("bank:2", 200, 0)
    private val c = Ledger.Balance("bank:3", 100, 0)
    private val list = listOf(a, b, c)

    @Test fun noOrderKeepsTheDefault() {
        assertEquals(list, Ledger.ordered(list, emptyList()))
    }

    @Test fun chosenOrderWins() {
        assertEquals(listOf(c, a, b), Ledger.ordered(list, listOf("bank:3", "bank:1", "bank:2")))
    }

    @Test fun newAccountsGoAfterTheChosenOnes() {
        // b is new (not in the saved order) and stays after the accounts the user ordered; a and c keep the saved order.
        assertEquals(listOf(c, a, b), Ledger.ordered(list, listOf("bank:3", "bank:1")))
        // Accounts in the order that no longer exist are simply ignored.
        assertEquals(listOf(b, a, c), Ledger.ordered(list, listOf("bank:gone", "bank:2")))
    }

    @Test fun unknownNamesAreIgnored() {
        assertEquals(list, Ledger.ordered(list, listOf("bank:x", "bank:y")))
    }
}
