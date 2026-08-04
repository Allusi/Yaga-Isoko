with open('app/src/main/java/com/example/ui/screens/chat/ChatDetailScreen.kt', 'r') as f:
    text = f.read()

start_marker = '@OptIn(ExperimentalMaterial3Api::class)\n@Composable\nfun ChatDetailScreen('
idx_start = text.find(start_marker)
print("idx_start:", idx_start)

end_marker = '@Composable\nprivate fun EmojiPickerSheet('
idx_helpers = text.find(end_marker)
print("idx_helpers:", idx_helpers)

if idx_start != -1 and idx_helpers != -1:
    part1 = text[:idx_start]
    part2 = text[idx_start:idx_helpers]
    part3 = text[idx_helpers:]
    
    new_text = part1 + "\n" + part3 + "\n" + part2
    with open('app/src/main/java/com/example/ui/screens/chat/ChatDetailScreen.kt', 'w') as f:
        f.write(new_text)
    print("Successfully reordered via Python script!")
else:
    print("Markers not found!")
