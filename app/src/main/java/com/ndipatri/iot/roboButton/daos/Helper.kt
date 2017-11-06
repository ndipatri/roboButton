package com.ndipatri.iot.roboButton.daos

import com.ndipatri.iot.googleproximity.models.api.Beacon
import java.math.BigDecimal

data class Money(val amount: BigDecimal, val currency: String)

data class User(val id: Int, val username: String, val email: String) {

    var counter = 0 // the initializer value is written directly to the backing field
        set(value) {
            if (value >= 0) field = value
        }


}


fun sendMoney(money: Money) {
    println("Sending ${money.amount}")
}

fun convertToDollars(money: Money): Money =
        when (money.currency) {
            "$" -> money
            "EUR" -> Money(money.amount * BigDecimal(1.1), "$")
            else -> throw IllegalArgumentException("not correct currency")
        }

fun BigDecimal.percent(percentage: Int) = this.multiply(BigDecimal(percentage)).divide(BigDecimal(100))

infix fun Int.percentOf(money: Money) = money.amount.multiply(BigDecimal(this).divide(BigDecimal(100)))

fun javaHelper(beacon: Beacon) {
    println("${beacon.advertisedId}")
}

private val Int.bd: BigDecimal
    get() {
        return BigDecimal(this)
}

fun findEmails(users : List<User>, predicate: (String) -> (Boolean)): List<User> {
    var usersWithEmails = ArrayList<User>()

    for (user in users) {
        if (predicate(user.email)) {
            usersWithEmails.add(user)
        }
    }

    return usersWithEmails
}

// Classes are final by default, need 'open' to allow inheritance
open class UserResult
data class Success (val users: List<User>): UserResult()
data class Failure (val message: String): UserResult()

fun <T> List<T>.filter(predicate: (T) -> Boolean): List<T> {

    val filtered = ArrayList<T>()
    for (item in this) {
        if (predicate(item)) {
            filtered.add(item)
        }
    }

    return filtered
}

open class A {
    open fun foo(i: Int = 10, j: String = "hi") {
        println("hi with $i")
    }
}

class B : A() {

    // no default value allowed
    override fun foo(i: Int, j: String) {
        println(j)
    }
}


fun main(args: Array<String>) {

    var b = B()
    b.foo()


    /**
    generateSequence {  }

    var money = Money(BigDecimal(120), "$")

    var tickets = Money(100.bd, "$")

    // useful 'data' feature to copy most of a DTO but not all, maybe.
    var popcorn = tickets.copy(amount = 200.bd)

    var bd1 = BigDecimal(10)

    println(bd1.percent(5))

    println(7 percentOf money)

    7.bd

    val train = Money(100.bd, "$")

    sendMoney(money)



    var users = listOf(User(username = "nick", id = 1, email = "ndipatri@gmail.com"),
            User(username = "nick", id = 1, email = "ndipatri@gmail.com"),
            User(username = "bob", id = 2, email = "bob@gmail.com"))

    // could be {value -> vallue.endsWith(".com")}.. but we borrow from Groovy and just
    // replace single parameter with 'it'
    var emails = findEmails(users, {it.startsWith("ndipatri")})
    println("Found Users with .com emails: $emails.")

    // when last parameter of a function is a lambda, you can provide lambda after the
    // function call as:
    findEmails(users) {
        it.endsWith(".com")
    }

    // but even this example isn't necessary as this all comes with streams in Kotlin:
    var filteredUsers =
        users.filter {it.email.endsWith(".com")}
             .sortedBy {it.id}
             .map { Pair(it.email, it.username) }
    println("Filtered users: $filteredUsers.")

    // Can do destructuring (convert returned value to its elemental types)
    var (id, username, email) =
            users.filter {it.email.endsWith(".com")}.first()

    println("Selected user $id, $username")

**/


}

