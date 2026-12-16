/*****************************************************************************\
     Snes9x - Portable Super Nintendo Entertainment System (TM) emulator.
                This file is licensed under the Snes9x License.
   For further information, consult the LICENSE file in the root directory.
\*****************************************************************************/

#include "snes9x.h"
#include "memmap.h"
#include "display.h"
#include "msu1.h"
#include "apu/resampler.h"
#include "apu/bapu/dsp/blargg_endian.h"
#include <cctype>
#include <fstream>
#include <string>
#include <sys/stat.h>
#include <vector>
#ifdef _WIN32
#ifndef WIN32_LEAN_AND_MEAN
#define WIN32_LEAN_AND_MEAN
#endif
#include <windows.h>
#else
#include <dirent.h>
#endif

STREAM dataStream = NULL;
STREAM audioStream = NULL;
uint32 audioLoopPos;
size_t partial_frames;

// Sample buffer
static Resampler *msu_resampler = NULL;

#ifdef UNZIP_SUPPORT
static int unzFindExtension(unzFile &file, const char *ext, bool restart = TRUE, bool print = TRUE, bool allowExact = FALSE)
{
    unz_file_info	info;
    int				port, l = strlen(ext), e = allowExact ? 0 : 1;

    if (restart)
        port = unzGoToFirstFile(file);
    else
        port = unzGoToNextFile(file);

    while (port == UNZ_OK)
    {
        int		len;
        char	name[132];

        unzGetCurrentFileInfo(file, &info, name, 128, NULL, 0, NULL, 0);
        len = strlen(name);

        if (len >= l + e && strcasecmp(name + len - l, ext) == 0 && unzOpenCurrentFile(file) == UNZ_OK)
        {
            if (print)
                printf("Using msu file %s", name);

            return (port);
        }

        port = unzGoToNextFile(file);
    }

    return (port);
}
#endif

static std::string msu1_to_lower(const std::string &s)
{
	std::string out = s;
	for (size_t i = 0; i < out.size(); ++i)
		out[i] = static_cast<char>(std::tolower(static_cast<unsigned char>(out[i])));
	return out;
}

static std::string msu1_find_in_dir_ci(const std::string &dir, const std::string &stem, const char *msu_ext)
{
	if (dir.empty() || !msu_ext || !msu_ext[0])
		return std::string();

	const std::string ext_lower = msu1_to_lower(msu_ext);
	const std::string stem_lower = msu1_to_lower(stem);
	const std::string target_exact = stem_lower + ext_lower;

	std::string target_underscore;
	if (ext_lower.size() > 4 && ext_lower[0] == '-' &&
		ext_lower.compare(ext_lower.size() - 4, 4, ".pcm") == 0)
	{
		target_underscore = stem_lower + "_" + ext_lower.substr(1);
	}

	const bool want_msu = (ext_lower == ".msu");
	const bool want_msu1_rom = (ext_lower == "msu1.rom");

	std::vector<std::string> dir_files;
#ifdef _WIN32
	std::string pattern = dir;
	if (!pattern.empty() && pattern.back() != '/' && pattern.back() != '\\')
		pattern += '\\';
	pattern += '*';
	WIN32_FIND_DATAA fd;
	HANDLE hFind = FindFirstFileA(pattern.c_str(), &fd);
	if (hFind != INVALID_HANDLE_VALUE)
	{
		do
		{
			if ((fd.dwFileAttributes & FILE_ATTRIBUTE_DIRECTORY) == 0)
				dir_files.emplace_back(fd.cFileName);
		}
		while (FindNextFileA(hFind, &fd));
		FindClose(hFind);
	}
#else
	DIR *dp = opendir(dir.c_str());
	if (dp)
	{
		struct dirent *ent = NULL;
		while ((ent = readdir(dp)) != NULL)
		{
			const char *dname = ent->d_name;
			if (!dname || (dname[0] == '.' && (dname[1] == '\0' || (dname[1] == '.' && dname[2] == '\0'))))
				continue;
#ifdef DT_DIR
			if (ent->d_type == DT_DIR)
				continue;
#endif
			dir_files.emplace_back(dname);
		}
		closedir(dp);
	}
#endif

	std::string matched_underscore;
	std::string matched_msu1_rom;
	std::vector<std::string> single_msu_candidates;

	for (size_t i = 0; i < dir_files.size(); ++i)
	{
		const std::string &name = dir_files[i];
		const std::string low = msu1_to_lower(name);

		if (!stem_lower.empty() && low == target_exact)
			return dir + SLASH_STR + name;

		if (!target_underscore.empty() && !stem_lower.empty() && low == target_underscore && matched_underscore.empty())
			matched_underscore = name;

		if ((want_msu1_rom || want_msu) && low == "msu1.rom" && matched_msu1_rom.empty())
			matched_msu1_rom = name;

		if (want_msu && low.size() >= 4 && low.compare(low.size() - 4, 4, ".msu") == 0)
			single_msu_candidates.push_back(name);
	}

	if (!matched_underscore.empty())
		return dir + SLASH_STR + matched_underscore;

	if (want_msu1_rom && !matched_msu1_rom.empty())
		return dir + SLASH_STR + matched_msu1_rom;

	if (want_msu)
	{
		if (single_msu_candidates.size() == 1)
			return dir + SLASH_STR + single_msu_candidates[0];
		if (single_msu_candidates.empty() && !matched_msu1_rom.empty())
			return dir + SLASH_STR + matched_msu1_rom;
	}

	return std::string();
}

STREAM S9xMSU1OpenFile(const char *msu_ext, bool skip_unpacked)
{
    auto filename = S9xGetFilename(msu_ext, ROMFILENAME_DIR);
	STREAM file = 0;

	if (!skip_unpacked)
	{
		file = OPEN_STREAM(filename.c_str(), "rb");
		if (!file)
		{
			std::string dir;
			std::string stem;
			if (!Memory.ROMFilename.empty())
			{
				auto slash = Memory.ROMFilename.find_last_of("/\\");
				if (slash != std::string::npos)
				{
					dir = (slash == 0) ? Memory.ROMFilename.substr(0, 1) : Memory.ROMFilename.substr(0, slash);
					std::string name = Memory.ROMFilename.substr(slash + 1);
					auto dot = name.rfind('.');
					stem = (dot != std::string::npos) ? name.substr(0, dot) : name;
				}
				else
				{
					dir = S9xGetDirectory(ROMFILENAME_DIR);
					auto dot = Memory.ROMFilename.rfind('.');
					stem = (dot != std::string::npos) ? Memory.ROMFilename.substr(0, dot) : Memory.ROMFilename;
				}
			}
			else
			{
				dir = S9xGetDirectory(ROMFILENAME_DIR);
			}

			if (!dir.empty() && !stem.empty())
			{
				std::string alt = dir + SLASH_STR + stem + msu_ext;
				file = OPEN_STREAM(alt.c_str(), "rb");
				if (file)
					filename = alt;
			}

			if (!file && !dir.empty() && msu_ext && strcasecmp(msu_ext, "msu1.rom") == 0)
			{
				std::string standalone = dir + SLASH_STR + "msu1.rom";
				file = OPEN_STREAM(standalone.c_str(), "rb");
				if (file)
					filename = standalone;
			}

			if (!file && !dir.empty())
			{
				std::string ci_match = msu1_find_in_dir_ci(dir, stem, msu_ext);
				if (!ci_match.empty())
				{
					file = OPEN_STREAM(ci_match.c_str(), "rb");
					if (file)
						filename = ci_match;
				}
			}
		}
		if (file)
			printf("Using msu file %s.\n", filename.c_str());
	}

#ifdef UNZIP_SUPPORT
    // look for msu1 pack file in the rom or patch dir if msu data file not found in rom dir
    if (!file)
    {
        auto zip_filename = S9xGetFilename(".msu1", ROMFILENAME_DIR);
		unzFile	unzFile = unzOpen(zip_filename.c_str());

		if (!unzFile)
		{
			zip_filename = S9xGetFilename(".msu1", PATCH_DIR);
			unzFile = unzOpen(zip_filename.c_str());
		}

        if (unzFile)
        {
            int	port = unzFindExtension(unzFile, msu_ext, true, true, true);
            if (port == UNZ_OK)
            {
                file = new unzStream(unzFile);
            }
            else
                unzClose(unzFile);
        }
    }
#endif

    return file;
}

static void AudioClose()
{
	if (audioStream)
	{
		CLOSE_STREAM(audioStream);
		audioStream = NULL;
	}
}

static bool AudioOpen()
{
	MSU1.MSU1_STATUS |= AudioError;

	AudioClose();

	std::string extension = "-" + std::to_string(MSU1.MSU1_CURRENT_TRACK) + ".pcm";

    audioStream = S9xMSU1OpenFile(extension.c_str());
	if (audioStream)
	{
		if (GETC_STREAM(audioStream) != 'M' ||
			GETC_STREAM(audioStream) != 'S' ||
			GETC_STREAM(audioStream) != 'U' ||
			GETC_STREAM(audioStream) != '1')
		{
			AudioClose();
			return false;
		}

        if (READ_STREAM((char *)&audioLoopPos, 4, audioStream) != 4)
		{
			AudioClose();
			return false;
		}
		audioLoopPos = GET_LE32(&audioLoopPos);
		audioLoopPos <<= 2;
		audioLoopPos += 8;

        MSU1.MSU1_AUDIO_POS = 8;

		MSU1.MSU1_STATUS &= ~AudioError;
		return true;
	}

	return false;
}

static void DataClose()
{
	if (dataStream)
	{
		CLOSE_STREAM(dataStream);
		dataStream = NULL;
	}
}

static bool DataOpen()
{
	DataClose();

    dataStream = S9xMSU1OpenFile(".msu");

	if(!dataStream)
		dataStream = S9xMSU1OpenFile("msu1.rom");

	return dataStream != NULL;
}

void S9xResetMSU(void)
{
	MSU1.MSU1_STATUS		= 0;
	MSU1.MSU1_DATA_SEEK		= 0;
	MSU1.MSU1_DATA_POS		= 0;
	MSU1.MSU1_TRACK_SEEK	= 0;
	MSU1.MSU1_CURRENT_TRACK = 0;
	MSU1.MSU1_RESUME_TRACK	= ~0u;
	MSU1.MSU1_VOLUME		= 0;
	MSU1.MSU1_CONTROL		= 0;
	MSU1.MSU1_AUDIO_POS		= 0;
	MSU1.MSU1_RESUME_POS	= 0;

	if (msu_resampler)
		msu_resampler->clear();

	partial_frames = 0;

	DataClose();

	AudioClose();

	Settings.MSU1 = S9xMSU1ROMExists();
}

void S9xMSU1Init(void)
{
	DataOpen();
}

void S9xMSU1DeInit(void)
{
	DataClose();
	AudioClose();
}

bool S9xMSU1ROMExists(void)
{
    STREAM s = S9xMSU1OpenFile(".msu");
	if (s)
	{
		CLOSE_STREAM(s);
		return true;
	}
    s = S9xMSU1OpenFile("msu1.rom");
	if (s)
	{
		CLOSE_STREAM(s);
		return true;
	}
#ifdef UNZIP_SUPPORT

	if (splitpath(Memory.ROMFilename).ext_is(".msu1"))
		return true;

	unzFile unzFile = unzOpen(S9xGetFilename(".msu1", ROMFILENAME_DIR).c_str());

	if(!unzFile)
		unzFile = unzOpen(S9xGetFilename(".msu1", PATCH_DIR).c_str());

	if (unzFile)
	{
		unzClose(unzFile);
		return true;
	}
#endif
    return false;
}

void S9xMSU1Generate(size_t sample_count)
{
	if (!msu_resampler)
		return;

	partial_frames += 4410 * (sample_count / 2);
	bool looped_once = false;

	while (partial_frames >= 3204)
	{
		if (MSU1.MSU1_STATUS & AudioPlaying && audioStream)
		{
			int32 sample;
			int16* left = (int16*)&sample;
			int16* right = left + 1;

			int bytes_read = READ_STREAM((char *)&sample, 4, audioStream);
			if (bytes_read == 4)
			{
				*left = ((int32)(int16)GET_LE16(left) * MSU1.MSU1_VOLUME / 255);
				*right = ((int32)(int16)GET_LE16(right) * MSU1.MSU1_VOLUME / 255);

				msu_resampler->push_sample(*left, *right);
				MSU1.MSU1_AUDIO_POS += 4;
				partial_frames -= 3204;
				looped_once = false;
			}
			else
			if (bytes_read >= 0 && !looped_once)
			{
				if (MSU1.MSU1_STATUS & AudioRepeating)
				{
					if (audioLoopPos < MSU1.MSU1_AUDIO_POS)
					{
						MSU1.MSU1_AUDIO_POS = audioLoopPos;
					}
					else // if the loop point is invalid, revert to start
					{
						MSU1.MSU1_AUDIO_POS = 8;
					}
					REVERT_STREAM(audioStream, static_cast<int64>(MSU1.MSU1_AUDIO_POS), 0);
					looped_once = true;
				}
				else
				{
					MSU1.MSU1_STATUS &= ~(AudioPlaying | AudioRepeating);
					REVERT_STREAM(audioStream, 8, 0);
					partial_frames -= 3204;
					msu_resampler->push_sample(0, 0);
				}
			}
			else
			{
				MSU1.MSU1_STATUS &= ~(AudioPlaying | AudioRepeating);
				partial_frames -= 3204;
				msu_resampler->push_sample(0, 0);
			}
		}
		else
		{
			MSU1.MSU1_STATUS &= ~(AudioPlaying | AudioRepeating);
			partial_frames -= 3204;
			msu_resampler->push_sample(0, 0);
		}
	}
}


uint8 S9xMSU1ReadPort(uint8 port)
{
	switch (port)
	{
	case 0:
		return MSU1.MSU1_STATUS | MSU1_REVISION;
	case 1:
    {
        if (MSU1.MSU1_STATUS & DataBusy)
            return 0;
        if (!dataStream)
            return 0;
        int data = GETC_STREAM(dataStream);
        if (data >= 0)
        {
            MSU1.MSU1_DATA_POS++;
            return data;
        }
        return 0;
    }
	case 2:
		return 'S';
	case 3:
		return '-';
	case 4:
		return 'M';
	case 5:
		return 'S';
	case 6:
		return 'U';
	case 7:
		return '1';
	}

	return 0;
}


void S9xMSU1WritePort(uint8 port, uint8 byte)
{
	switch (port)
	{
	case 0:
		MSU1.MSU1_DATA_SEEK &= 0xFFFFFF00;
		MSU1.MSU1_DATA_SEEK |= byte << 0;
		break;
	case 1:
		MSU1.MSU1_DATA_SEEK &= 0xFFFF00FF;
		MSU1.MSU1_DATA_SEEK |= byte << 8;
		break;
	case 2:
		MSU1.MSU1_DATA_SEEK &= 0xFF00FFFF;
		MSU1.MSU1_DATA_SEEK |= byte << 16;
		break;
	case 3:
		MSU1.MSU1_DATA_SEEK &= 0x00FFFFFF;
		MSU1.MSU1_DATA_SEEK |= static_cast<uint32>(byte) << 24;
		MSU1.MSU1_DATA_POS = MSU1.MSU1_DATA_SEEK;
        if (dataStream)
        {
            REVERT_STREAM(dataStream, static_cast<int64>(MSU1.MSU1_DATA_POS), 0);
        }
		break;
	case 4:
		MSU1.MSU1_TRACK_SEEK &= 0xFF00;
		MSU1.MSU1_TRACK_SEEK |= byte;
		break;
	case 5:
		MSU1.MSU1_TRACK_SEEK &= 0x00FF;
		MSU1.MSU1_TRACK_SEEK |= (byte << 8);
		MSU1.MSU1_CURRENT_TRACK = MSU1.MSU1_TRACK_SEEK;

		MSU1.MSU1_STATUS &= ~AudioPlaying;
		MSU1.MSU1_STATUS &= ~AudioRepeating;

		if (AudioOpen())
		{
			if (MSU1.MSU1_CURRENT_TRACK == MSU1.MSU1_RESUME_TRACK)
			{
				MSU1.MSU1_AUDIO_POS = (MSU1.MSU1_RESUME_POS >= 8) ? MSU1.MSU1_RESUME_POS : 8;
				MSU1.MSU1_RESUME_POS = 0;
				MSU1.MSU1_RESUME_TRACK = ~0u;
			}
			else
			{
				MSU1.MSU1_AUDIO_POS = 8;
			}

            REVERT_STREAM(audioStream, static_cast<int64>(MSU1.MSU1_AUDIO_POS), 0);
		}
		break;
	case 6:
		MSU1.MSU1_VOLUME = byte;
		break;
	case 7:
		if (MSU1.MSU1_STATUS & (AudioBusy | AudioError))
			break;

		MSU1.MSU1_STATUS = (MSU1.MSU1_STATUS & ~0x30) | ((byte & 0x03) << 4);

		if ((byte & (Play | Resume)) == Resume)
		{
			MSU1.MSU1_RESUME_TRACK = MSU1.MSU1_CURRENT_TRACK;
			MSU1.MSU1_RESUME_POS = MSU1.MSU1_AUDIO_POS;
		}
		break;
	}
}

size_t S9xMSU1Samples(void)
{
	return msu_resampler ? msu_resampler->space_filled() : 0;
}

void S9xMSU1SetOutput(Resampler *resampler)
{
	msu_resampler = resampler;
}

void S9xMSU1PostLoadState(void)
{
	if (DataOpen())
	{
        REVERT_STREAM(dataStream, static_cast<int64>(MSU1.MSU1_DATA_POS), 0);
	}

	if ((MSU1.MSU1_STATUS & AudioPlaying) || (!(MSU1.MSU1_STATUS & AudioError) && MSU1.MSU1_AUDIO_POS >= 8))
	{
		uint32 savedPosition = MSU1.MSU1_AUDIO_POS;

		if (AudioOpen())
		{
            REVERT_STREAM(audioStream, 4, 0);
            if (READ_STREAM((char *)&audioLoopPos, 4, audioStream) == 4)
			{
				audioLoopPos = GET_LE32(&audioLoopPos);
				audioLoopPos <<= 2;
				audioLoopPos += 8;
			}

			MSU1.MSU1_AUDIO_POS = savedPosition;
            REVERT_STREAM(audioStream, static_cast<int64>(MSU1.MSU1_AUDIO_POS), 0);
		}
		else
		{
			MSU1.MSU1_STATUS &= ~(AudioPlaying | AudioRepeating);
			MSU1.MSU1_STATUS |= AudioError;
		}
	}

	if (msu_resampler)
		msu_resampler->clear();

	partial_frames = 0;
}
