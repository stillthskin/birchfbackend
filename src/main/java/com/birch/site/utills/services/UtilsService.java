package com.birch.site.utills.services;




import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;


@Service
@RequiredArgsConstructor
public class UtilsService {

//    private final ParameterService parameterService;
//    private final SRPeriodService srPeriodService;
    private final SecureRandom random = new SecureRandom();


//    public boolean check_if_is_production() {
//        return true;
//    }
//
//    public Parameter getSysParameter(String _jspValue) {
//        try {
//            if (this.parameterService == null) {
//                return new Parameter();
//            }
//
//            Map<String, Object> map = new HashMap<>();
//            map.put("jspName", _jspValue);
//            Parameter parameter = this.parameterService.fetchSysParameterMv(_jspValue);
//            if (parameter.getJspValue() != null) {
//                return parameter;
//            } else {
//                return new Parameter();
//            }
//        } catch (Exception ex) {
//            //ex.printStackTrace();
//            return new Parameter();
//        }
//    }
//
//    public SRPeriod getCurrentPeriod() {
//
//
//        Calendar now = Calendar.getInstance(); // Gets the current date and time
//        int year = now.get(Calendar.YEAR);
//        // Gets the current date and time
//        int month = now.get(Calendar.MONTH) + 1;
//
//        return srPeriodService.fetchPeriodMv(month, year);
//
//
//    }


    public String generateOtp() {
        int otp = 100000 + random.nextInt(900000); // 6-digit
        return String.valueOf(otp);
    }


    public String generate10CharPasswordStream(){
        final String ALPHA_NUMERIC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
         final String DIGITS = "0123456789";
         final SecureRandom secureRandom = new SecureRandom();

        return secureRandom.ints(10,0,ALPHA_NUMERIC.length())
                .mapToObj(ALPHA_NUMERIC::charAt)
                .map(Objects::toString)
                .collect(Collectors.joining());

    }


    public String generateOtpStr() {
        final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz"; // excludes O and l
        final String DIGITS = "23456789"; // excludes 0 and 1
        final String ALL = LETTERS + DIGITS;

        final SecureRandom secureRandom = new SecureRandom();

        // Start with a random letter
        StringBuilder otp = new StringBuilder();
        otp.append(LETTERS.charAt(secureRandom.nextInt(LETTERS.length())));

        // Add the rest (e.g. 7 more characters)
        int remainingLength = 7; // total length 8
        for (int i = 0; i < remainingLength; i++) {
            otp.append(ALL.charAt(secureRandom.nextInt(ALL.length())));
        }

        return otp.toString();
    }



}