{-# LANGUAGE OverloadedStrings #-}

{-
 - SIMJOT - No Derivatives License
 - 
 - Copyright (c) 2024-2025 Ilgaz Mehmetoğlu.
 - 
 - See LICENSE for full terms.
 -}

module Simjot.Poetry.Internal
  ( countSyllables
  , estimateStress
  , extractRhymeKey
  , isVowel
  , getPhoneme
  ) where

import Data.Text (Text)
import qualified Data.Text as T
import Data.Char (toLower)

-- | Count syllables in a word using heuristics
countSyllables :: Text -> Int
countSyllables word
  | T.null cleaned = 0
  | Just count <- lookup cleaned syllableOverrides = count
  | otherwise = max minimumForSuffix $ vowelGroups - silentE - silentEd - specialEnding
  where
    cleaned = T.toLower $ T.filter isAlpha word
    isAlpha c = c >= 'a' && c <= 'z'
    
    -- Count vowel groups
    vowelGroups = countVowelGroups cleaned
    
    -- Silent 'e' at end
    silentE = if T.length cleaned > 2 
              && T.last cleaned == 'e' 
              && not (isVowel $ T.index cleaned (T.length cleaned - 2))
              && T.index cleaned (T.length cleaned - 2) /= 'l'
              && not (cleaned `elem` silentEExceptions)
              then 1 else 0
    
    -- Most -ed endings are silent unless preceded by t or d.
    silentEd = if T.length cleaned > 3
               && T.takeEnd 2 cleaned == "ed"
               && T.index cleaned (T.length cleaned - 3) `notElem` ['t', 'd']
               then 1 else 0

    specialEnding = if "ious" `T.isInfixOf` cleaned || "eous" `T.isInfixOf` cleaned
                    then 1 else 0

    minimumForSuffix
      | "ism" `T.isSuffixOf` cleaned = 2
      | "ity" `T.isSuffixOf` cleaned = 2
      | otherwise = 1

syllableOverrides :: [(Text, Int)]
syllableOverrides =
  [ ("every", 3), ("evening", 3), ("different", 3), ("interesting", 4)
  , ("beautiful", 3), ("favorite", 3), ("family", 3), ("chocolate", 3)
  , ("comfortable", 4), ("vegetable", 4), ("camera", 3), ("actually", 4)
  , ("probably", 3), ("especially", 5), ("unfortunately", 5)
  , ("area", 3), ("idea", 3), ("real", 1), ("really", 2)
  , ("fire", 1), ("desire", 2), ("hour", 1), ("flower", 2)
  , ("poem", 2), ("poet", 2), ("poetry", 3), ("quiet", 2)
  , ("science", 2), ("patient", 2), ("ancient", 2), ("ocean", 2)
  , ("heaven", 2), ("seven", 2), ("rhythm", 2), ("naive", 2), ("cafe", 2)
  ]

silentEExceptions :: [Text]
silentEExceptions =
  [ "be", "he", "me", "we", "she", "the", "cafe", "forte", "finale"
  , "recipe", "adobe", "coyote", "karate", "maybe", "sesame", "simile"
  , "apostrophe"
  ]

-- | Count vowel groups (consecutive vowels count as one)
countVowelGroups :: Text -> Int
countVowelGroups = go False 0 . T.unpack
  where
    go _ n []     = n
    go prev n (c:cs)
      | isVowel c && not prev = go True (n + 1) cs
      | isVowel c             = go True n cs
      | otherwise             = go False n cs

-- | Check if character is a vowel
isVowel :: Char -> Bool
isVowel c = toLower c `elem` ("aeiouy" :: String)

-- | Estimate stress pattern for a word
estimateStress :: Text -> [Bool]
estimateStress word
  | sylCount <= 1 = [True]
  | sylCount == 2 = estimateTwoSyllable word
  | otherwise     = estimateMultiSyllable word sylCount
  where
    sylCount = countSyllables word

-- | Estimate stress for two-syllable words
estimateTwoSyllable :: Text -> [Bool]
estimateTwoSyllable word
  -- Common unstressed-stressed patterns (iambic)
  | hasPrefix ["a", "be", "de", "re", "un", "en", "em", "in", "im"] = [False, True]
  -- Common stressed-unstressed patterns (trochaic)
  | hasSuffix ["ly", "ness", "ment", "ful", "less", "ing", "ed"] = [True, False]
  | otherwise = [True, False]  -- Default trochaic
  where
    lower = T.toLower word
    hasPrefix ps = any (`T.isPrefixOf` lower) ps
    hasSuffix ss = any (`T.isSuffixOf` lower) ss

-- | Estimate stress for multi-syllable words
estimateMultiSyllable :: Text -> Int -> [Bool]
estimateMultiSyllable word n
  -- Words ending in -tion, -sion typically stress penultimate
  | hasSuffix ["tion", "sion"] = replicate (n-2) False ++ [True, False]
  -- Words ending in -ic stress antepenultimate
  | hasSuffix ["ic"] = replicate (n-2) False ++ [True, False]
  -- Default: alternating with primary stress on first/second
  | hasPrefix ["a", "be", "de", "re"] = False : alternating (n-1)
  | otherwise = alternating n
  where
    lower = T.toLower word
    hasSuffix ss = any (`T.isSuffixOf` lower) ss
    hasPrefix ps = any (`T.isPrefixOf` lower) ps
    alternating m = take m $ cycle [True, False]

-- | Extract rhyme key from word (last vowel sound onwards)
extractRhymeKey :: Text -> Text
extractRhymeKey word
  | T.null cleaned = ""
  | T.null normalized = ""
  | null vowelStarts = T.takeEnd 2 normalized
  | "ear" `T.isPrefixOf` rawKey = T.drop 1 rawKey
  | "y" `T.isPrefixOf` rawKey = T.cons 'i' (T.drop 1 rawKey)
  | otherwise = rawKey
  where
    cleaned = T.toLower $ T.filter isAlpha word
    isAlpha c = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
    normalized
      | T.length cleaned > 2
      , T.last cleaned == 'e'
      , let previous = T.index cleaned (T.length cleaned - 2)
      , not (isVowel previous)
      , previous /= 'l'
      , cleaned `notElem` silentEExceptions = T.init cleaned
      | otherwise = cleaned
    indexed = zip [0..] (T.unpack normalized)
    vowelStarts =
      [ i
      | (i, c) <- indexed
      , isVowel c
      , i == 0 || not (isVowel (T.index normalized (i - 1)))
      ]
    rawKey = T.drop (last vowelStarts) normalized

-- | Get phoneme representation (simplified)
getPhoneme :: Char -> Text
getPhoneme c = case toLower c of
  'a' -> "AE"
  'e' -> "EH"
  'i' -> "IH"
  'o' -> "OH"
  'u' -> "UH"
  'y' -> "IY"
  'b' -> "B"
  'c' -> "K"
  'd' -> "D"
  'f' -> "F"
  'g' -> "G"
  'h' -> "HH"
  'j' -> "JH"
  'k' -> "K"
  'l' -> "L"
  'm' -> "M"
  'n' -> "N"
  'p' -> "P"
  'q' -> "K"
  'r' -> "R"
  's' -> "S"
  't' -> "T"
  'v' -> "V"
  'w' -> "W"
  'x' -> "KS"
  'z' -> "Z"
  _   -> ""
