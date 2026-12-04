package com.mousa.recleagueapp.dto;

import java.util.List;

/**
 * What happened when someone dropped out.
 *
 * @param removed  the signup that was deleted
 * @param promoted waitlisted players who were moved into the freed spot(s), in order
 */
public record WithdrawalResult(SignupView removed, List<SignupView> promoted) {}
