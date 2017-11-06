package com.ndipatri.iot.roboButton.daos;

import java.math.BigDecimal;

public class JavaHelper {

    public static final void main(String[] args) {

        Money money = new Money(new BigDecimal(15), "$");

        HelperKt.sendMoney(money);
    }
}
