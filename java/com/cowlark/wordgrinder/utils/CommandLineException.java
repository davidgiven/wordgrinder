package com.cowlark.wordgrinder.utils;

import java.security.InvalidParameterException;

/* Report an error that can be shown directly to the command-line user. */
public class CommandLineException extends InvalidParameterException
{
    public CommandLineException(String message)
    {
        super(message);
    }

    public CommandLineException(String message, Throwable cause)
    {
        super(message, cause);
    }
}
