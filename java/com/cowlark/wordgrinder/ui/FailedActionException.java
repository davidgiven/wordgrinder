package com.cowlark.wordgrinder.ui;

/**
 * Reports an action failure, optionally with a message to display to the user.
 */
public class FailedActionException extends Exception
{
    public FailedActionException()
    {
    }

    public FailedActionException(String message)
    {
        super(message);
    }
}
